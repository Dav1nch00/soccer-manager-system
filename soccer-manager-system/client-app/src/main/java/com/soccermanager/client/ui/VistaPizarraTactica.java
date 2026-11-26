package com.soccermanager.client.ui;

import com.soccermanager.client.builders.PlanDeJuegoBuilder;
import com.soccermanager.client.network.MotorConexion;
import com.soccermanager.common.dto.JugadorDTO;
import com.soccermanager.common.dto.PlanDeJuegoDTO;
import com.soccermanager.common.dto.SalaEstadoDTO;
import com.soccermanager.common.enums.EstrategiaEnum;
import com.soccermanager.common.enums.FormacionEnum;
import com.soccermanager.common.enums.PosicionEnum;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.stream.Collectors;

/**
 * Vista de la Pizarra Táctica: Alineación con PlanDeJuegoBuilder, selección de esquema,
 * sustituciones y estrategia. Cualquier DT simula la siguiente jornada del calendario
 * servidor sin depender de confirmaciones ni temporizadores.
 */
public class VistaPizarraTactica {

    private final MotorConexion motorConexion;
    private final PlanDeJuegoBuilder builder;
    private final List<JugadorDTO> plantillaCompleta;
    private String clubId;
    private String clubNombre;

    public VistaPizarraTactica(MotorConexion motorConexion) {
        this.motorConexion = motorConexion;
        this.builder = new PlanDeJuegoBuilder();
        this.plantillaCompleta = new ArrayList<>();
    }

    public void inicializarAlineacionPredeterminada(String clubId, String clubNombre, List<JugadorDTO> plantilla) {
        this.clubId = clubId;
        this.clubNombre = clubNombre;
        actualizarPlantillaTrasJornada(plantilla);

        builder.setClub(clubId, clubNombre);
        builder.setFormacion(FormacionEnum.F_4_4_2);
        builder.setEstrategia(EstrategiaEnum.POSESION);
        autoAlinearSegunFormacion();
    }

    /** Recarga energía/estado del servidor conservando la formación y estrategia elegidas. */
    public void actualizarPlantillaTrasJornada(List<JugadorDTO> plantilla) {
        this.plantillaCompleta.clear();
        if (plantilla != null) {
            this.plantillaCompleta.addAll(plantilla);
        }
        if (this.clubId != null && this.clubNombre != null) {
            autoAlinearSegunFormacion();
        }
    }

    /**
     * Auto-alinea los 11 titulares exactos según el esquema táctico activo
     * seleccionando los futbolistas habilitados con mayor media general.
     */
    public void autoAlinearSegunFormacion() {
        builder.limpiarTitulares();
        FormacionEnum f = builder.getFormacion();

        alinearMejoresPorPosicion(PosicionEnum.PORTERO, f.getPorteros());
        alinearMejoresPorPosicion(PosicionEnum.DEFENSA, f.getDefensas());
        alinearMejoresPorPosicion(PosicionEnum.MEDIOCAMPISTA, f.getMediocampistas());
        alinearMejoresPorPosicion(PosicionEnum.DELANTERO, f.getDelanteros());
    }

    private void alinearMejoresPorPosicion(PosicionEnum pos, int requeridos) {
        List<JugadorDTO> disponibles = plantillaCompleta.stream()
                .filter(j -> j.getPosicion() == pos && j.isDisponible())
                .sorted((a, b) -> Double.compare(b.getMediaGeneral(), a.getMediaGeneral()))
                .collect(Collectors.toList());

        int count = 0;
        for (JugadorDTO j : disponibles) {
            if (count >= requeridos) break;
            builder.agregarTitular(j);
            count++;
        }
    }

    public boolean gestionarPizarra(Scanner scanner, String usuario) {
        while (true) {
            // El calendario del servidor indica la jornada que se simulará a continuación.
            try {
                com.soccermanager.common.dto.CalendarioDTO calendario =
                        motorConexion.obtenerCalendario(clubId);
                if (calendario.isFinalizado()) {
                    System.out.println("\n🏆 Torneo finalizado: ya se jugaron todas las jornadas.");
                } else {
                    System.out.println("\n📅 Próxima jornada " + calendario.getJornada() + "/"
                            + calendario.getTotalJornadas() + ": " + calendario.getClubNombre()
                            + " vs " + calendario.getRivalNombre()
                            + (calendario.isEsLocal() ? " (local)" : " (visitante)"));
                }
            } catch (Exception ignored) {
            }

            System.out.println("==================================================================");
            System.out.println("                     PIZARRA TÁCTICA DEL MÁNAGER                  ");
            System.out.println("==================================================================");
            System.out.println("  Club:       " + clubNombre);
            System.out.println("  Formación:  " + builder.getFormacion().getEtiqueta() +
                    " | Estrategia: " + builder.getEstrategia().getNombre());
            System.out.println("  Titulares:  " + builder.getCantidadTitularesActual() + " / 11 convocados");
            System.out.println("------------------------------------------------------------------");

            List<JugadorDTO> titulares = builder.getTitularesActuales();
            for (int i = 0; i < titulares.size(); i++) {
                JugadorDTO j = titulares.get(i);
                System.out.printf("  %2d. [%-3s] #%-2d %-18s | Media: %4.1f | %3d%% energ.%n",
                        (i + 1), j.getPosicion().getAbreviatura(), j.getDorsal(),
                        j.getNombre(), j.getMediaGeneral(), j.getEnergia());
            }

            System.out.println("------------------------------------------------------------------");
            System.out.println("1. Cambiar Formación Táctica (re-alinea automáticamente posiciones)");
            System.out.println("2. Cambiar Filosofía de Juego (Patrón Strategy)");
            System.out.println("3. Sustituir / Modificar un Futbolista Titular");
            System.out.println("4. Re-alinear Automáticamente 11 Titulares (Mejores Medias)");
            System.out.println("5. CONFIRMAR PLAN Y SIMULAR JORNADA");
            System.out.println("6. Volver al Menú Principal");
            System.out.print("\nSeleccione opción (1-6): ");

            String op = scanner.nextLine().trim();

            if ("1".equals(op)) {
                cambiarFormacion(scanner);
            } else if ("2".equals(op)) {
                cambiarEstrategia(scanner);
            } else if ("3".equals(op)) {
                sustituirTitular(scanner);
            } else if ("4".equals(op)) {
                autoAlinearSegunFormacion();
                System.out.println(">> ¡Titulares re-alineados automáticamente con los mejores disponibles!\n");
            } else if ("5".equals(op)) {
                boolean exito = confirmarYSimular(scanner, usuario);
                if (exito) return true;
            } else if ("6".equals(op)) {
                return false;
            } else {
                System.out.println(">> Opción inválida. Intente de nuevo.\n");
            }
        }
    }

    private void cambiarFormacion(Scanner scanner) {
        System.out.println("\nSeleccione Esquema:");
        System.out.println("1. 4-4-2 (Equilibrado Clásico - 1 POR, 4 DEF, 4 MED, 2 DEL)");
        System.out.println("2. 4-3-3 (Ofensivo por Bandas - 1 POR, 4 DEF, 3 MED, 3 DEL)");
        System.out.println("3. 5-3-2 (Muro Defensivo con Carrileros - 1 POR, 5 DEF, 3 MED, 2 DEL)");
        System.out.println("4. 3-5-2 (Población en Mediocampo - 1 POR, 3 DEF, 5 MED, 2 DEL)");
        System.out.print("Opción (1-4): ");
        String f = scanner.nextLine().trim();
        switch (f) {
            case "2": builder.setFormacion(FormacionEnum.F_4_3_3); break;
            case "3": builder.setFormacion(FormacionEnum.F_5_3_2); break;
            case "4": builder.setFormacion(FormacionEnum.F_3_5_2); break;
            default: builder.setFormacion(FormacionEnum.F_4_4_2); break;
        }

        // Auto-alinear titulares a la nueva distribución reglamentaria
        autoAlinearSegunFormacion();
        System.out.println(">> Formación actualizada a: " + builder.getFormacion().getEtiqueta());
        System.out.println(">> Titulares auto-alineados a las nuevas posiciones requeridas.\n");
    }

    private void cambiarEstrategia(Scanner scanner) {
        System.out.println("\nSeleccione Filosofía de Juego (Patrón Strategy):");
        System.out.println("1. Posesión (Control paciente; vulnerable al contraataque)");
        System.out.println("2. Contraataque (Transición fulgurante; bonificación ante Posesión)");
        System.out.println("3. Presión Alta (Recuperación en campo rival; alto desgaste y faltas)");
        System.out.println("4. Bloque Bajo (Solidez extrema en área propia; desgaste mínimo)");
        System.out.print("Opción (1-4): ");
        String e = scanner.nextLine().trim();
        switch (e) {
            case "2": builder.setEstrategia(EstrategiaEnum.CONTRAATAQUE); break;
            case "3": builder.setEstrategia(EstrategiaEnum.PRESION_ALTA); break;
            case "4": builder.setEstrategia(EstrategiaEnum.BLOQUE_BAJO); break;
            default: builder.setEstrategia(EstrategiaEnum.POSESION); break;
        }
        System.out.println(">> Estrategia actualizada a: " + builder.getEstrategia().getNombre() + "\n");
    }

    private void sustituirTitular(Scanner scanner) {
        List<JugadorDTO> titulares = builder.getTitularesActuales();
        List<JugadorDTO> suplentes = plantillaCompleta.stream()
                .filter(p -> titulares.stream().noneMatch(t -> t.getIdJugador().equalsIgnoreCase(p.getIdJugador())))
                .collect(Collectors.toList());

        if (suplentes.isEmpty()) {
            System.out.println(">> No hay suplentes adicionales en la plantilla.\n");
            return;
        }

        System.out.println("\n--- JUGADORES TITULARES ACTUALES ---");
        for (int i = 0; i < titulares.size(); i++) {
            JugadorDTO j = titulares.get(i);
            System.out.printf("  %2d. [%s] #%d %s (Media: %.1f)%n", (i + 1), j.getPosicion().getAbreviatura(), j.getDorsal(), j.getNombre(), j.getMediaGeneral());
        }

        System.out.print("\nIngrese el número del titular a sustituir (1-" + titulares.size() + ", o 0 para cancelar): ");
        String selTitular = scanner.nextLine().trim();
        int idxTitular;
        try {
            idxTitular = Integer.parseInt(selTitular);
            if (idxTitular == 0) return;
            if (idxTitular < 1 || idxTitular > titulares.size()) {
                System.out.println(">> Selección inválida.\n");
                return;
            }
        } catch (NumberFormatException ex) {
            System.out.println(">> Entrada no numérica.\n");
            return;
        }

        JugadorDTO sale = titulares.get(idxTitular - 1);

        // Suplentes que coincidan en la misma posición y estén disponibles
        List<JugadorDTO> candidatos = suplentes.stream()
                .filter(s -> s.getPosicion() == sale.getPosicion() && s.isDisponible())
                .collect(Collectors.toList());

        if (candidatos.isEmpty()) {
            System.out.println(">> No hay suplentes disponibles en la posición " + sale.getPosicion() + " para mantener la formación.\n");
            return;
        }

        System.out.println("\n--- SUPLENTES DISPONIBLES EN POSICIÓN [" + sale.getPosicion().getAbreviatura() + "] ---");
        for (int i = 0; i < candidatos.size(); i++) {
            JugadorDTO s = candidatos.get(i);
            System.out.printf("  %2d. #%d %s (Media: %.1f | Energía: %d%%)%n", (i + 1), s.getDorsal(), s.getNombre(), s.getMediaGeneral(), s.getEnergia());
        }

        System.out.print("\nSeleccione el suplente que ingresa (1-" + candidatos.size() + ", o 0 para cancelar): ");
        String selSuplente = scanner.nextLine().trim();
        try {
            int idxSuplente = Integer.parseInt(selSuplente);
            if (idxSuplente == 0) return;
            if (idxSuplente < 1 || idxSuplente > candidatos.size()) {
                System.out.println(">> Selección inválida.\n");
                return;
            }

            JugadorDTO entra = candidatos.get(idxSuplente - 1);
            builder.removerTitular(sale.getIdJugador());
            builder.agregarTitular(entra);

            System.out.println(">> Sustitución realizada: Sale " + sale.getNombre() + " -> Entra " + entra.getNombre() + ".\n");
        } catch (Exception ex) {
            System.out.println(">> Error al realizar la sustitución: " + ex.getMessage() + "\n");
        }
    }

    private boolean confirmarYSimular(Scanner scanner, String usuario) {
        try {
            // Validar con el Patrón Builder
            System.out.println("\nValidando alineación con PlanDeJuegoBuilder...");
            PlanDeJuegoDTO plan = builder.build();
            System.out.println(">> ¡Alineación verificada con éxito! (11 titulares hábiles).");

            // Enviar plan táctico al servidor
            motorConexion.enviarPlanJuego(usuario, plan);

            // Solicitar simulación de la siguiente jornada del calendario
            System.out.println("Enviando orden de simulación al servidor...");
            SalaEstadoDTO sala = motorConexion.solicitarSimulacion(usuario);
            System.out.println(">> " + sala.getMensaje());
            System.out.println(">> Ya puedes volver a entrar a la pizarra para simular la siguiente jornada.");

            return true;
        } catch (IllegalStateException e) {
            System.out.println(">> ERROR DE VALIDACIÓN TÁCTICA: " + e.getMessage() + "\n");
            return false;
        } catch (IOException | InterruptedException e) {
            System.out.println(">> ERROR DE COMUNICACIÓN CON EL SERVIDOR: " + e.getMessage() + "\n");
            return false;
        }
    }
}
