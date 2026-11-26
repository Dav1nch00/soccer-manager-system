package com.soccermanager.server.services;

import com.soccermanager.common.dto.CalendarioDTO;
import com.soccermanager.common.enums.EstrategiaEnum;
import com.soccermanager.common.enums.FormacionEnum;
import com.soccermanager.common.enums.PosicionEnum;
import com.soccermanager.server.domain.model.Club;
import com.soccermanager.server.domain.model.Jugador;

import java.util.*;

/**
 * Gestor maestro del torneo. Almacena la nómina de clubes participantes,
 * sus plantillas completas y el calendario deportivo.
 */
public class GestorLiga {

    /**
     * Calendario round-robin de 4 clubes: 3 jornadas, 2 partidos por fecha.
     * Cada par se almacena como {local, visitante}.
     */
    private static final List<List<String[]>> CALENDARIO = List.of(
            List.of(
                    new String[]{"club-bar", "club-bvb"},
                    new String[]{"club-ars", "club-acm"}
            ),
            List.of(
                    new String[]{"club-bar", "club-acm"},
                    new String[]{"club-bvb", "club-ars"}
            ),
            List.of(
                    new String[]{"club-bar", "club-ars"},
                    new String[]{"club-bvb", "club-acm"}
            )
    );

    private final Map<String, Club> clubesPorId;
    private int jornadaActual;

    public GestorLiga() {
        this.clubesPorId = new LinkedHashMap<>();
        this.jornadaActual = 1;
        inicializarLigaPredeterminada();
    }

    private void inicializarLigaPredeterminada() {
        registrarClubCompleto("club-bar", "FC Barcelona", "Barcelona", "Spotify Camp Nou",
                FormacionEnum.F_4_3_3, EstrategiaEnum.POSESION, 3);
        registrarClubCompleto("club-bvb", "Borussia Dortmund", "Dortmund", "Signal Iduna Park",
                FormacionEnum.F_4_2_3_1, EstrategiaEnum.PRESION_ALTA, 2);
        registrarClubCompleto("club-ars", "Arsenal FC", "Londres", "Emirates Stadium",
                FormacionEnum.F_4_3_3, EstrategiaEnum.CONTRAATAQUE, 2);
        registrarClubCompleto("club-acm", "AC Milan", "Milán", "San Siro",
                FormacionEnum.F_4_2_3_1, EstrategiaEnum.BLOQUE_BAJO, 1);
    }

    private void registrarClubCompleto(String id, String nombre, String ciudad, String estadio,
                                       FormacionEnum formacion, EstrategiaEnum estrategia, int bonificacion) {
        Club club = new Club(id, nombre, ciudad, estadio);
        club.setFormacionPredeterminada(formacion);
        club.setEstrategiaPredeterminada(estrategia);
        registrarPlantilla(club, bonificacion);
        clubesPorId.put(id, club);
    }

    /**
     * 11 titulares + 7 suplentes (1 POR, 2 DEF, 2 MED, 2 DEL) para cada club.
     * La bonificación diferencia levemente el potencial de cada plantilla.
     */
    private void registrarPlantilla(Club club, int bonificacion) {
        String id = club.getIdClub();
        String nombre = club.getNombre();

        // Portero
        club.agregarJugador(jugador(id, 1, "Portero " + nombre, 1, PosicionEnum.PORTERO,
                65, 68, 30, 84, 82, bonificacion));

        // Defensas
        club.agregarJugador(jugador(id, 2, "Lateral Der " + nombre, 2, PosicionEnum.DEFENSA,
                80, 72, 45, 76, 78, bonificacion));
        club.agregarJugador(jugador(id, 3, "Central Uno " + nombre, 3, PosicionEnum.DEFENSA,
                72, 68, 40, 82, 85, bonificacion));
        club.agregarJugador(jugador(id, 4, "Central Dos " + nombre, 4, PosicionEnum.DEFENSA,
                70, 70, 38, 80, 83, bonificacion));
        club.agregarJugador(jugador(id, 5, "Lateral Izq " + nombre, 5, PosicionEnum.DEFENSA,
                78, 74, 48, 75, 77, bonificacion));

        // Mediocampistas
        club.agregarJugador(jugador(id, 6, "Volante Def " + nombre, 6, PosicionEnum.MEDIOCAMPISTA,
                74, 80, 60, 79, 82, bonificacion));
        club.agregarJugador(jugador(id, 7, "Volante Mixto " + nombre, 8, PosicionEnum.MEDIOCAMPISTA,
                76, 82, 70, 72, 79, bonificacion));
        club.agregarJugador(jugador(id, 8, "Extremo Der " + nombre, 7, PosicionEnum.MEDIOCAMPISTA,
                86, 78, 74, 55, 73, bonificacion));
        club.agregarJugador(jugador(id, 9, "Enganche " + nombre, 10, PosicionEnum.MEDIOCAMPISTA,
                78, 88, 80, 50, 70, bonificacion));

        // Delanteros
        club.agregarJugador(jugador(id, 10, "Extremo Izq " + nombre, 11, PosicionEnum.DELANTERO,
                88, 76, 78, 45, 74, bonificacion));
        club.agregarJugador(jugador(id, 11, "Centrodelantero " + nombre, 9, PosicionEnum.DELANTERO,
                82, 74, 88, 48, 80, bonificacion));

        // Suplentes (al menos 6)
        club.agregarJugador(jugador(id, 12, "Suplente Portero " + nombre, 12, PosicionEnum.PORTERO,
                62, 65, 28, 80, 78, bonificacion));
        club.agregarJugador(jugador(id, 13, "Suplente Defensa Uno " + nombre, 13, PosicionEnum.DEFENSA,
                72, 66, 38, 74, 76, bonificacion));
        club.agregarJugador(jugador(id, 14, "Suplente Defensa Dos " + nombre, 14, PosicionEnum.DEFENSA,
                68, 70, 35, 78, 75, bonificacion));
        club.agregarJugador(jugador(id, 15, "Suplente Medio Uno " + nombre, 15, PosicionEnum.MEDIOCAMPISTA,
                74, 76, 65, 70, 76, bonificacion));
        club.agregarJugador(jugador(id, 16, "Suplente Medio Dos " + nombre, 16, PosicionEnum.MEDIOCAMPISTA,
                80, 74, 70, 62, 72, bonificacion));
        club.agregarJugador(jugador(id, 17, "Suplente Delantero Uno " + nombre, 17, PosicionEnum.DELANTERO,
                82, 70, 78, 42, 72, bonificacion));
        club.agregarJugador(jugador(id, 18, "Suplente Delantero Dos " + nombre, 18, PosicionEnum.DELANTERO,
                78, 72, 80, 40, 70, bonificacion));
    }

    private Jugador jugador(String clubId, int indice, String nombre, int dorsal,
                            PosicionEnum posicion, int velocidad, int pase, int tiro,
                            int defensa, int fisico, int bonificacion) {
        return new Jugador(clubId + "-" + indice, nombre, dorsal, posicion, clubId,
                ajustar(velocidad, bonificacion), ajustar(pase, bonificacion),
                ajustar(tiro, bonificacion), ajustar(defensa, bonificacion),
                ajustar(fisico, bonificacion));
    }

    private int ajustar(int valor, int bonificacion) {
        return Math.max(40, Math.min(99, valor + bonificacion));
    }

    public Optional<Club> obtenerClubPorId(String id) {
        return Optional.ofNullable(clubesPorId.get(id));
    }

    public List<Club> listarClubes() {
        return new ArrayList<>(clubesPorId.values());
    }

    public Club obtenerPrimerClub() {
        return clubesPorId.values().iterator().next();
    }

    // --- Calendario autoritativo del torneo ---

    public int getJornadaActual() {
        return jornadaActual;
    }

    public int getTotalJornadas() {
        return CALENDARIO.size();
    }

    public boolean isTorneoFinalizado() {
        return jornadaActual > CALENDARIO.size();
    }

    public void avanzarJornada() {
        if (!isTorneoFinalizado()) {
            jornadaActual++;
        }
    }

    public void reiniciarCalendario() {
        this.jornadaActual = 1;
    }

    /** Partidos de la jornada vigente como pares {local, visitante}. */
    public List<String[]> getPartidosJornadaActual() {
        if (isTorneoFinalizado()) {
            return List.of();
        }
        return CALENDARIO.get(jornadaActual - 1);
    }

    /**
     * Devuelve el rival que el servidor tiene programado para el club indicado.
     * Es la única fuente usada por scouting y por la simulación.
     */
    public CalendarioDTO obtenerCalendario(String clubId) {
        Club club = clubId != null ? clubesPorId.get(clubId) : null;

        CalendarioDTO dto = new CalendarioDTO(
                Math.min(jornadaActual, getTotalJornadas()),
                getTotalJornadas(),
                clubId,
                club != null ? club.getNombre() : clubId,
                null,
                null,
                true,
                isTorneoFinalizado()
        );

        if (clubId == null || isTorneoFinalizado()) {
            return dto;
        }

        for (String[] partido : getPartidosJornadaActual()) {
            boolean esLocal = partido[0].equalsIgnoreCase(clubId);
            boolean esVisitante = partido[1].equalsIgnoreCase(clubId);
            if (!esLocal && !esVisitante) {
                continue;
            }

            String rivalId = esLocal ? partido[1] : partido[0];
            Club rival = clubesPorId.get(rivalId);
            dto.setRivalId(rivalId);
            dto.setRivalNombre(rival != null ? rival.getNombre() : rivalId);
            dto.setEsLocal(esLocal);
            break;
        }

        return dto;
    }
}
