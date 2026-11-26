package com.soccermanager.server.engine;

import com.soccermanager.common.dto.IncidenciaDTO;
import com.soccermanager.common.dto.ResultadoPartidoDTO;
import com.soccermanager.common.enums.FormacionEnum;
import com.soccermanager.common.enums.PosicionEnum;
import com.soccermanager.common.enums.TipoIncidenciaEnum;
import com.soccermanager.server.domain.model.Club;
import com.soccermanager.server.domain.model.Equipo;
import com.soccermanager.server.domain.model.Jugador;
import com.soccermanager.server.domain.strategy.PosesionStrategy;
import com.soccermanager.server.domain.strategy.PresionAltaStrategy;
import com.soccermanager.server.engine.pipeline.ContextoPartido;
import com.soccermanager.server.engine.pipeline.FiltroCalculoTactico;
import com.soccermanager.server.engine.pipeline.FiltroConsolidacion;
import com.soccermanager.server.engine.pipeline.FiltroDesgaste;
import com.soccermanager.server.engine.pipeline.FiltroSimulacionEventos;
import com.soccermanager.server.engine.pipeline.FiltroValidacion;
import com.soccermanager.server.engine.pipeline.PipelinePartidos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Verifica que el motor produzca eventos y estadísticas futbolísticamente creíbles. */
public class SimulacionRealistaTest {

    private Club crearClub(String id, String nombre) {
        Club club = new Club(id, nombre, "Ciudad " + id, "Estadio " + id);
        club.agregarJugador(new Jugador(id + "-por", "POR " + nombre, 1, PosicionEnum.PORTERO,
                id, 65, 68, 30, 84, 82));
        for (int i = 1; i <= 4; i++) {
            club.agregarJugador(new Jugador(id + "-def" + i, "DEF " + i + " " + nombre, i + 1,
                    PosicionEnum.DEFENSA, id, 75, 70, 42, 80, 80));
        }
        for (int i = 1; i <= 4; i++) {
            club.agregarJugador(new Jugador(id + "-med" + i, "MED " + i + " " + nombre, i + 5,
                    PosicionEnum.MEDIOCAMPISTA, id, 78, 82, 72, 68, 76));
        }
        for (int i = 1; i <= 2; i++) {
            club.agregarJugador(new Jugador(id + "-del" + i, "DEL " + i + " " + nombre, i + 9,
                    PosicionEnum.DELANTERO, id, 85, 76, 88, 45, 78));
        }
        return club;
    }

    private Equipo crearEquipo(Club club) {
        Equipo equipo = new Equipo(club.getIdClub(), club.getNombre(), FormacionEnum.F_4_4_2);
        for (Jugador j : club.getPlantilla()) {
            equipo.agregarTitular(j);
        }
        return equipo;
    }

    private ResultadoPartidoDTO simular(long semilla) {
        Club local = crearClub("loc", "Local");
        Club visitante = crearClub("vis", "Visitante");
        ContextoPartido contexto = new ContextoPartido("p-" + semilla, 1, local, visitante,
                crearEquipo(local), crearEquipo(visitante),
                new PosesionStrategy(), new PresionAltaStrategy());

        PipelinePartidos pipeline = new PipelinePartidos(List.of(
                new FiltroValidacion(),
                new FiltroCalculoTactico(),
                new FiltroSimulacionEventos(new Random(semilla)),
                new FiltroDesgaste(new Random(semilla + 1000)),
                new FiltroConsolidacion()
        ));
        return pipeline.ejecutar(contexto);
    }

    @Test
    public void elPorteroNuncaApareceComoGoleador() {
        int totalGoles = 0;
        for (long semilla = 0; semilla < 80; semilla++) {
            for (IncidenciaDTO inc : simular(semilla).getIncidencias()) {
                if (inc.getTipo() != TipoIncidenciaEnum.GOL) continue;
                totalGoles++;
                assertNotEquals(PosicionEnum.PORTERO, jugadorDe(inc));
                assertFalse(inc.getJugadorId().contains("-por"));
                assertFalse(inc.getNombreJugador().startsWith("POR "));
            }
        }
        assertTrue(totalGoles > 20, "La muestra debe contener goles suficientes para ser representativa");
    }

    @Test
    public void estadisticasYMarcadorSonCoherentes() {
        int partidos = 120;
        int golesTotales = 0;
        int maxGolesPartido = 0;

        for (long semilla = 0; semilla < partidos; semilla++) {
            ResultadoPartidoDTO r = simular(semilla);
            int goles = r.getGolesLocal() + r.getGolesVisitante();
            golesTotales += goles;
            maxGolesPartido = Math.max(maxGolesPartido, goles);

            assertTrue(r.getTirosLocal() >= r.getGolesLocal());
            assertTrue(r.getTirosVisitante() >= r.getGolesVisitante());
            assertTrue(r.getTirosAPuertaLocal() <= r.getTirosLocal());
            assertTrue(r.getTirosAPuertaVisitante() <= r.getTirosVisitante());
            assertTrue(r.getTirosAPuertaLocal() >= r.getGolesLocal());
            assertTrue(r.getTirosAPuertaVisitante() >= r.getGolesVisitante());
            assertTrue(r.getFaltasLocal() > 0 && r.getFaltasVisitante() > 0);
            assertEquals(100, r.getPosesionLocal() + r.getPosesionVisitante());

            long golesEnIncidencias = r.getIncidencias().stream()
                    .filter(i -> i.getTipo() == TipoIncidenciaEnum.GOL).count();
            assertEquals(goles, golesEnIncidencias, "Cada gol debe tener su incidencia");
        }

        double promedio = (double) golesTotales / partidos;
        assertTrue(promedio >= 1.5 && promedio <= 5.0,
                "Promedio de goles por partido fuera de rango realista: " + promedio);
        assertTrue(maxGolesPartido <= 9, "Marcador demasiado abultado: " + maxGolesPartido);
    }

    @Test
    public void incidenciasEstanOrdenadasPorMinuto() {
        for (long semilla = 0; semilla < 25; semilla++) {
            List<Integer> minutos = new ArrayList<>();
            for (IncidenciaDTO inc : simular(semilla).getIncidencias()) {
                minutos.add(inc.getMinuto());
            }
            List<Integer> ordenados = new ArrayList<>(minutos);
            ordenados.sort(Integer::compareTo);
            assertEquals(ordenados, minutos, "El detalle del partido debe mostrar los eventos en orden cronológico");
        }
    }

    @Test
    public void lasCalificacionesNoDependenDeEstadisticasAcumuladas() {
        Map<String, Double> sinHistorial = simularConHistorial(7, false);
        Map<String, Double> conHistorial = simularConHistorial(7, true);
        assertEquals(sinHistorial, conHistorial,
                "Un delantero con 30 goles en su carrera no debe recibir mejor nota por eso");
    }

    private Map<String, Double> simularConHistorial(long semilla, boolean cargarHistorial) {
        Club local = crearClub("loc", "Local");
        Club visitante = crearClub("vis", "Visitante");
        if (cargarHistorial) {
            for (Jugador j : local.getPlantilla()) {
                j.setGoles(30);
                j.setAsistencias(25);
                j.setPartidosJugados(80);
            }
        }
        ContextoPartido contexto = new ContextoPartido("p", 1, local, visitante,
                crearEquipo(local), crearEquipo(visitante),
                new PosesionStrategy(), new PresionAltaStrategy());
        PipelinePartidos pipeline = new PipelinePartidos(List.of(
                new FiltroValidacion(), new FiltroCalculoTactico(),
                new FiltroSimulacionEventos(new Random(semilla)),
                new FiltroDesgaste(new Random(semilla + 1000)), new FiltroConsolidacion()
        ));
        return pipeline.ejecutar(contexto).getCalificacionesJugadores();
    }

    /** Localiza el jugador de una incidencia usando el club que corresponda. */
    private PosicionEnum jugadorDe(IncidenciaDTO inc) {
        Club local = crearClub("loc", "Local");
        Club visitante = crearClub("vis", "Visitante");
        for (Jugador j : local.getPlantilla()) {
            if (j.getIdJugador().equals(inc.getJugadorId())) return j.getPosicion();
        }
        for (Jugador j : visitante.getPlantilla()) {
            if (j.getIdJugador().equals(inc.getJugadorId())) return j.getPosicion();
        }
        fail("Jugador de la incidencia no encontrado: " + inc.getJugadorId());
        return null;
    }
}
