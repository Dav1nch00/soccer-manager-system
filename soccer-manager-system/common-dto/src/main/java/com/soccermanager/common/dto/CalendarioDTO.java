package com.soccermanager.common.dto;

import java.io.Serializable;

/**
 * Información autoritativa del calendario del torneo para un club.
 * El servidor es la única fuente del rival de la jornada: scouting, cliente
 * de consola y simulación consumen este mismo DTO.
 */
public class CalendarioDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private int jornada;
    private int totalJornadas;
    private String clubId;
    private String clubNombre;
    private String rivalId;
    private String rivalNombre;
    private boolean esLocal;
    private boolean finalizado;

    public CalendarioDTO() {
        this.totalJornadas = 0;
    }

    public CalendarioDTO(int jornada, int totalJornadas, String clubId, String clubNombre,
                         String rivalId, String rivalNombre, boolean esLocal, boolean finalizado) {
        this.jornada = jornada;
        this.totalJornadas = totalJornadas;
        this.clubId = clubId;
        this.clubNombre = clubNombre;
        this.rivalId = rivalId;
        this.rivalNombre = rivalNombre;
        this.esLocal = esLocal;
        this.finalizado = finalizado;
    }

    public int getJornada() {
        return jornada;
    }

    public void setJornada(int jornada) {
        this.jornada = jornada;
    }

    public int getTotalJornadas() {
        return totalJornadas;
    }

    public void setTotalJornadas(int totalJornadas) {
        this.totalJornadas = totalJornadas;
    }

    public String getClubId() {
        return clubId;
    }

    public void setClubId(String clubId) {
        this.clubId = clubId;
    }

    public String getClubNombre() {
        return clubNombre;
    }

    public void setClubNombre(String clubNombre) {
        this.clubNombre = clubNombre;
    }

    public String getRivalId() {
        return rivalId;
    }

    public void setRivalId(String rivalId) {
        this.rivalId = rivalId;
    }

    public String getRivalNombre() {
        return rivalNombre;
    }

    public void setRivalNombre(String rivalNombre) {
        this.rivalNombre = rivalNombre;
    }

    public boolean isEsLocal() {
        return esLocal;
    }

    public void setEsLocal(boolean esLocal) {
        this.esLocal = esLocal;
    }

    public boolean isFinalizado() {
        return finalizado;
    }

    public void setFinalizado(boolean finalizado) {
        this.finalizado = finalizado;
    }

    @Override
    public String toString() {
        return "CalendarioDTO{" +
                "jornada=" + jornada + "/" + totalJornadas +
                ", club=" + clubNombre +
                ", rival=" + rivalNombre +
                ", esLocal=" + esLocal +
                ", finalizado=" + finalizado +
                '}';
    }
}
