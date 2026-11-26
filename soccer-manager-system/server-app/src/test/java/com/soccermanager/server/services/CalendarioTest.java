package com.soccermanager.server.services;

import com.soccermanager.common.dto.CalendarioDTO;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * El calendario del servidor es la fuente autoritativa del rival de cada jornada.
 */
public class CalendarioTest {

    @Test
    public void testCadaClubTieneUnRivalEnCadaJornada() {
        GestorLiga liga = new GestorLiga();
        List<String> clubes = liga.listarClubes().stream().map(c -> c.getIdClub()).toList();

        assertEquals(3, liga.getTotalJornadas());

        for (int jornada = 1; jornada <= liga.getTotalJornadas(); jornada++) {
            Set<String> rivalesVistos = new HashSet<>();
            for (String clubId : clubes) {
                CalendarioDTO calendario = liga.obtenerCalendario(clubId);
                assertEquals(jornada, calendario.getJornada());
                assertFalse(calendario.isFinalizado());
                assertNotNull(calendario.getRivalId(), "El club " + clubId + " debe tener rival en la jornada " + jornada);
                assertNotEquals(clubId, calendario.getRivalId(), "Un club no puede jugar contra sí mismo.");
                assertTrue(clubes.contains(calendario.getRivalId()));
                rivalesVistos.add(calendario.getRivalId());
            }
            assertEquals(clubes.size(), rivalesVistos.size(),
                    "El calendario debe ser una permutación: cada rival aparece una sola vez.");

            liga.avanzarJornada();
        }

        assertTrue(liga.isTorneoFinalizado());
        assertTrue(liga.getPartidosJornadaActual().isEmpty());
        for (String clubId : clubes) {
            CalendarioDTO calendario = liga.obtenerCalendario(clubId);
            assertTrue(calendario.isFinalizado());
            assertNull(calendario.getRivalId());
        }
    }

    @Test
    public void testRivalEsSimetricoDentroDeLaMismaJornada() {
        GestorLiga liga = new GestorLiga();
        for (String clubId : List.of("club-bar", "club-bvb", "club-ars", "club-acm")) {
            CalendarioDTO calendario = liga.obtenerCalendario(clubId);
            CalendarioDTO rival = liga.obtenerCalendario(calendario.getRivalId());
            assertEquals(clubId, rival.getRivalId());
            assertEquals(calendario.isEsLocal(), !rival.isEsLocal());
        }
    }
}
