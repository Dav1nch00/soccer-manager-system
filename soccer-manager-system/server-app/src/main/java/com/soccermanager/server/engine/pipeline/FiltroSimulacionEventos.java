package com.soccermanager.server.engine.pipeline;

import com.soccermanager.common.dto.IncidenciaDTO;
import com.soccermanager.common.enums.PosicionEnum;
import com.soccermanager.common.enums.TipoIncidenciaEnum;
import com.soccermanager.server.domain.model.Equipo;
import com.soccermanager.server.domain.model.Jugador;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Filtro 3: Simula los 90 minutos en seis tramos de 15 minutos.
 *
 * El modelo es estocástico pero coerente: primero se generan tiros a partir de los
 * goles esperados (xG) de cada equipo, después se decide si el tiro va a puerta y,
 * finalmente, si entra. El anotador se elige entre los jugadores con perfil goleador
 * (nunca el portero) y la asistencia recae preferentemente en el organizador del equipo.
 * Las calificaciones usan únicamente lo ocurrido en este partido, no la estadística
 * acumulada de jornadas anteriores.
 */
public class FiltroSimulacionEventos implements FiltroPartido {

    private static final int TRAMOS = 6;
    private static final double GOLES_ESPERADOS_BASE = 1.20;
    private static final double VENTAJA_LOCAL = 1.12;
    private static final double DESVENTAJA_VISITANTE = 0.92;
    private static final double PROBABILIDAD_TIRO_A_PUERTA = 0.42;
    private static final double CONVERSION_GOL = 0.11;

    private static final String[] FINALIZACIONES_CON_ASISTENCIA = {
            "Remate cruzado tras el pase de %s",
            "Cabezazo en el área tras el centro de %s",
            "Definición a primer toque tras el pase de %s",
            "Ajuste al segundo palo tras una jugada preparada por %s"
    };

    private static final String[] FINALIZACIONES_INDIVIDUALES = {
            "Remate desde la frontal del área",
            "Contragolpe culminado con un disparo ajustado",
            "Gol de falta directa",
            "Rebote aprovechado dentro del área pequeña"
    };

    private final Random random;

    public FiltroSimulacionEventos() {
        this(new Random());
    }

    public FiltroSimulacionEventos(Random random) {
        this.random = random;
    }

    @Override
    public ContextoPartido procesar(ContextoPartido contexto) {
        if (contexto == null || !contexto.isValido()) return contexto;

        Estadisticas statsLocal = new Estadisticas();
        Estadisticas statsVisitante = new Estadisticas();

        double ataqueLocal = contexto.getEquipoLocal().calcularPoderOfensivo()
                * (1.0 + contexto.getModLocal().getBonoOfensivo());
        double defensaVisitante = contexto.getEquipoVisitante().calcularPoderDefensivo()
                * (1.0 + contexto.getModVisitante().getBonoDefensivo());
        double ataqueVisitante = contexto.getEquipoVisitante().calcularPoderOfensivo()
                * (1.0 + contexto.getModVisitante().getBonoOfensivo());
        double defensaLocal = contexto.getEquipoLocal().calcularPoderDefensivo()
                * (1.0 + contexto.getModLocal().getBonoDefensivo());

        double posesionLocal = contexto.getPosesionLocal() / 100.0;
        double factorPosLocal = 0.85 + 0.30 * posesionLocal;
        double factorPosVisitante = 0.85 + 0.30 * (1.0 - posesionLocal);

        int tirosLocal = 0;
        int tirosVisitante = 0;
        int tirosAPuertaLocal = 0;
        int tirosAPuertaVisitante = 0;

        for (int tramo = 1; tramo <= TRAMOS; tramo++) {
            int minutoBase = (tramo - 1) * 15;

            int diferencia = contexto.getGolesLocal() - contexto.getGolesVisitante();
            double efectoMarcador = limitar(diferencia, -2, 2) * 0.07;

            double xgLocal = GOLES_ESPERADOS_BASE
                    * limitar(ataqueLocal / Math.max(1.0, defensaVisitante), 0.55, 1.80)
                    * factorPosLocal * VENTAJA_LOCAL * (1.0 - efectoMarcador) / TRAMOS;
            double xgVisitante = GOLES_ESPERADOS_BASE
                    * limitar(ataqueVisitante / Math.max(1.0, defensaLocal), 0.55, 1.80)
                    * factorPosVisitante * DESVENTAJA_VISITANTE * (1.0 + efectoMarcador) / TRAMOS;

            Ocasiones ocasionesLocal = simularOcasiones(xgLocal, minutoBase, tramo);
            Ocasiones ocasionesVisitante = simularOcasiones(xgVisitante, minutoBase, tramo);

            tirosLocal += ocasionesLocal.tiros;
            tirosVisitante += ocasionesVisitante.tiros;
            tirosAPuertaLocal += ocasionesLocal.tirosAPuerta;
            tirosAPuertaVisitante += ocasionesVisitante.tirosAPuerta;

            for (int minutoGol : ocasionesLocal.minutosGol) {
                registrarGol(contexto, statsLocal, contexto.getEquipoLocal(),
                        contexto.getClubLocal().getNombre(), minutoGol, true);
            }
            for (int minutoGol : ocasionesVisitante.minutosGol) {
                registrarGol(contexto, statsVisitante, contexto.getEquipoVisitante(),
                        contexto.getClubVisitante().getNombre(), minutoGol, false);
            }

            statsLocal.faltas += poisson(1.5 * contexto.getModLocal().getFactorFaltas());
            statsVisitante.faltas += poisson(1.5 * contexto.getModVisitante().getFactorFaltas());

            evaluarDisciplina(contexto, statsLocal, contexto.getEquipoLocal(),
                    contexto.getClubLocal().getNombre(), minuto(tramo), contexto.getModLocal().getFactorFaltas());
            evaluarDisciplina(contexto, statsVisitante, contexto.getEquipoVisitante(),
                    contexto.getClubVisitante().getNombre(), minuto(tramo), contexto.getModVisitante().getFactorFaltas());
        }

        contexto.setTirosLocal(tirosLocal);
        contexto.setTirosVisitante(tirosVisitante);
        contexto.setTirosAPuertaLocal(tirosAPuertaLocal);
        contexto.setTirosAPuertaVisitante(tirosAPuertaVisitante);
        contexto.setFaltasLocal(statsLocal.faltas);
        contexto.setFaltasVisitante(statsVisitante.faltas);

        calcularCalificaciones(contexto, statsLocal, statsVisitante);
        return contexto;
    }

    /** Genera los tiros de un tramo y resuelve cuáles van a puerta y cuáles entran. */
    private Ocasiones simularOcasiones(double golesEsperados, int minutoBase, int tramo) {
        Ocasiones ocasiones = new Ocasiones();
        ocasiones.tiros = Math.min(12, poisson(golesEsperados / CONVERSION_GOL));

        for (int i = 0; i < ocasiones.tiros; i++) {
            if (random.nextDouble() >= PROBABILIDAD_TIRO_A_PUERTA) continue;

            ocasiones.tirosAPuerta++;
            if (random.nextDouble() >= CONVERSION_GOL / PROBABILIDAD_TIRO_A_PUERTA) continue;

            int minuto = minutoBase + 1 + random.nextInt(tramo == TRAMOS ? 15 : 14);
            ocasiones.minutosGol.add(minuto);
        }
        return ocasiones;
    }

    private void registrarGol(ContextoPartido ctx, Estadisticas stats, Equipo equipoAnotador,
                              String nombreClub, int minuto, boolean esLocal) {
        List<Jugador> titulares = equipoAnotador.getTodosLosTitulares();

        Jugador anotador = seleccionarAnotador(titulares, stats);
        if (anotador == null) return;
        Jugador asistente = seleccionarAsistente(titulares, anotador, stats);

        anotador.registrarGol();
        stats.goles.merge(anotador.getIdJugador(), 1, Integer::sum);
        if (asistente != null) {
            asistente.registrarAsistencia();
            stats.asistencias.merge(asistente.getIdJugador(), 1, Integer::sum);
        }

        if (esLocal) {
            ctx.agregarGolLocal();
        } else {
            ctx.agregarGolVisitante();
        }

        String descripcion;
        if (asistente != null) {
            String plantilla = FINALIZACIONES_CON_ASISTENCIA[
                    random.nextInt(FINALIZACIONES_CON_ASISTENCIA.length)];
            descripcion = String.format(plantilla, asistente.getNombre());
        } else {
            descripcion = FINALIZACIONES_INDIVIDUALES[
                    random.nextInt(FINALIZACIONES_INDIVIDUALES.length)];
        }

        IncidenciaDTO inc = new IncidenciaDTO(minuto, TipoIncidenciaEnum.GOL, equipoAnotador.getClubId(),
                nombreClub, anotador.getIdJugador(), anotador.getNombre(), descripcion);
        if (asistente != null) {
            inc.setAsistenteId(asistente.getIdJugador());
            inc.setNombreAsistente(asistente.getNombre());
        }
        ctx.agregarIncidencia(inc);
    }

    private void evaluarDisciplina(ContextoPartido ctx, Estadisticas stats, Equipo equipo,
                                   String nombreClub, int minuto, double factorFaltas) {
        double probabilidad = Math.min(0.45, 0.20 * factorFaltas);
        if (random.nextDouble() >= probabilidad) return;

        List<Jugador> candidatos = new ArrayList<>(equipo.getTodosLosTitulares());
        candidatos.removeIf(j -> stats.expulsados.contains(j.getIdJugador()));
        if (candidatos.isEmpty()) return;

        Jugador infractor = seleccionarPorPeso(candidatos, j -> pesoFalta(j, stats));
        String id = infractor.getIdJugador();
        int amarillas = stats.amarillas.getOrDefault(id, 0);

        if (amarillas >= 1 && random.nextDouble() < 0.12) {
            infractor.registrarTarjetaAmarilla();
            infractor.registrarTarjetaRoja();
            stats.amarillas.put(id, amarillas + 1);
            stats.expulsados.add(id);
            ctx.agregarIncidencia(new IncidenciaDTO(minuto, TipoIncidenciaEnum.TARJETA_ROJA,
                    equipo.getClubId(), nombreClub, id, infractor.getNombre(),
                    "Doble amarilla: expulsado por protestar"));
        } else if (random.nextDouble() < 0.025) {
            infractor.registrarTarjetaRoja();
            stats.expulsados.add(id);
            ctx.agregarIncidencia(new IncidenciaDTO(minuto, TipoIncidenciaEnum.TARJETA_ROJA,
                    equipo.getClubId(), nombreClub, id, infractor.getNombre(),
                    "Roja directa por una entrada descalificadora"));
        } else {
            infractor.registrarTarjetaAmarilla();
            stats.amarillas.put(id, amarillas + 1);
            ctx.agregarIncidencia(new IncidenciaDTO(minuto, TipoIncidenciaEnum.TARJETA_AMARILLA,
                    equipo.getClubId(), nombreClub, id, infractor.getNombre(),
                    "Amonestado por una infracción táctica"));
        }
    }

    /** El portero jamás aparece entre los goleadores; delanteros y mediocampistas concentran el peso. */
    private double pesoGol(Jugador j, Estadisticas stats) {
        if (j.getPosicion() == PosicionEnum.PORTERO) return 0.0;

        double porPosicion = switch (j.getPosicion()) {
            case DELANTERO -> 1.0;
            case MEDIOCAMPISTA -> 0.42;
            case DEFENSA -> 0.07;
            default -> 0.0;
        };
        double poder = Math.pow(Math.max(35, j.getTiro()) / 80.0, 2.2);
        double rendimiento = j.getEstado().obtenerFactorRendimiento();
        double energia = 0.65 + 0.35 * (j.getEnergia() / 100.0);
        int golesPrevios = stats.goles.getOrDefault(j.getIdJugador(), 0);

        return porPosicion * poder * rendimiento * energia / (1.0 + 0.30 * golesPrevios);
    }

    /** La asistencia premia el pase y excluye al propio anotador y al portero. */
    private double pesoAsistencia(Jugador j, Jugador anotador, Estadisticas stats) {
        if (j.getPosicion() == PosicionEnum.PORTERO) return 0.0;
        if (!j.getEstado().puedeJugar()) return 0.0;
        if (j.getIdJugador().equals(anotador.getIdJugador())) return 0.0;

        double porPosicion = switch (j.getPosicion()) {
            case MEDIOCAMPISTA -> 1.0;
            case DELANTERO -> 0.55;
            case DEFENSA -> 0.30;
            default -> 0.0;
        };
        double poder = Math.pow(Math.max(40, j.getPase()) / 80.0, 2.0);
        int asistenciasPrevias = stats.asistencias.getOrDefault(j.getIdJugador(), 0);

        return porPosicion * poder / (1.0 + 0.4 * asistenciasPrevias);
    }

    private double pesoFalta(Jugador j, Estadisticas stats) {
        if (stats.expulsados.contains(j.getIdJugador())) return 0.0;
        if (!j.getEstado().puedeJugar()) return 0.0;
        double porPosicion = switch (j.getPosicion()) {
            case DEFENSA -> 1.0;
            case MEDIOCAMPISTA -> 0.85;
            case DELANTERO -> 0.45;
            case PORTERO -> 0.05;
        };
        return porPosicion * (1.0 + 0.3 * stats.amarillas.getOrDefault(j.getIdJugador(), 0));
    }

    private Jugador seleccionarAnotador(List<Jugador> jugadores, Estadisticas stats) {
        return seleccionarPorPeso(jugadores, j -> pesoGol(j, stats));
    }

    private Jugador seleccionarAsistente(List<Jugador> jugadores, Jugador anotador, Estadisticas stats) {
        if (random.nextDouble() < 0.30) return null; // 30% de jugadas individuales
        return seleccionarPorPeso(jugadores, j -> pesoAsistencia(j, anotador, stats));
    }

    private Jugador seleccionarPorPeso(List<Jugador> jugadores,
                                       java.util.function.ToDoubleFunction<Jugador> peso) {
        double total = 0.0;
        for (Jugador j : jugadores) {
            total += Math.max(0.0, peso.applyAsDouble(j));
        }
        if (total <= 0.0) return null;

        double objetivo = random.nextDouble() * total;
        double acumulado = 0.0;
        for (Jugador j : jugadores) {
            acumulado += Math.max(0.0, peso.applyAsDouble(j));
            if (objetivo < acumulado) return j;
        }
        return jugadores.get(jugadores.size() - 1);
    }

    private void calcularCalificaciones(ContextoPartido ctx, Estadisticas local, Estadisticas visitante) {
        asignarNotasEquipo(ctx, ctx.getEquipoLocal(), local,
                ctx.getGolesLocal(), ctx.getGolesVisitante(),
                ctx.getGolesLocal() > ctx.getGolesVisitante(),
                ctx.getGolesLocal() == ctx.getGolesVisitante(),
                ctx.getPosesionLocal());
        asignarNotasEquipo(ctx, ctx.getEquipoVisitante(), visitante,
                ctx.getGolesVisitante(), ctx.getGolesLocal(),
                ctx.getGolesVisitante() > ctx.getGolesLocal(),
                ctx.getGolesLocal() == ctx.getGolesVisitante(),
                ctx.getPosesionVisitante());
    }

    private void asignarNotasEquipo(ContextoPartido ctx, Equipo equipo, Estadisticas stats,
                                    int golesEquipo, int golesRival, boolean gano, boolean empato,
                                    int posesion) {
        for (Jugador j : equipo.getTodosLosTitulares()) {
            String id = j.getIdJugador();
            double nota = 6.0;
            nota += gano ? 0.7 : (empato ? 0.2 : -0.5);
            nota += 1.2 * stats.goles.getOrDefault(id, 0);
            nota += 0.9 * stats.asistencias.getOrDefault(id, 0);
            nota -= 0.4 * stats.amarillas.getOrDefault(id, 0);
            if (stats.expulsados.contains(id)) nota -= 2.5;

            switch (j.getPosicion()) {
                case PORTERO -> {
                    if (golesRival == 0) nota += 0.9;
                    else if (golesRival >= 3) nota -= 1.0;
                    else nota -= 0.15 * golesRival;
                }
                case DEFENSA -> {
                    if (golesRival == 0) nota += 0.4;
                    else if (golesRival >= 3) nota -= 0.6;
                }
                case MEDIOCAMPISTA -> nota += (posesion - 50) / 40.0;
                case DELANTERO -> {
                    if (golesEquipo == 0) nota -= 0.4;
                }
            }

            nota += (random.nextDouble() - 0.5) * 0.5;
            nota = limitar(nota, 4.0, 10.0);
            nota = Math.round(nota * 10.0) / 10.0;

            j.registrarParticipacion(nota);
            ctx.registrarCalificacion(id, nota);
        }
    }

    /** Muestreo Poisson (Knuth); lambda siempre pequeña en este modelo. */
    private int poisson(double lambda) {
        if (lambda <= 0.0) return 0;
        double limite = Math.exp(-lambda);
        int k = 0;
        double producto = 1.0;
        do {
            k++;
            producto *= random.nextDouble();
        } while (producto > limite);
        return k - 1;
    }

    private static int minuto(int tramo) {
        return (tramo - 1) * 15 + 1 + (tramo == TRAMOS ? 14 : 13);
    }

    private static double limitar(double valor, double minimo, double maximo) {
        return Math.max(minimo, Math.min(maximo, valor));
    }

    /** Estadísticas exclusivas de este encuentro (nunca se mezclan con las de la carrera). */
    private static class Estadisticas {
        private final Map<String, Integer> goles = new HashMap<>();
        private final Map<String, Integer> asistencias = new HashMap<>();
        private final Map<String, Integer> amarillas = new HashMap<>();
        private final Set<String> expulsados = new HashSet<>();
        private int faltas;
    }

    private static class Ocasiones {
        private int tiros;
        private int tirosAPuerta;
        private final List<Integer> minutosGol = new ArrayList<>();
    }
}
