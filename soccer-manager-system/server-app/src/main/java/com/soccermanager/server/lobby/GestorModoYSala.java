package com.soccermanager.server.lobby;

import com.soccermanager.common.dto.PlanDeJuegoDTO;
import com.soccermanager.common.dto.SalaEstadoDTO;
import com.soccermanager.common.enums.EstadoSalaEnum;
import com.soccermanager.common.enums.EstrategiaEnum;
import com.soccermanager.common.enums.FormacionEnum;
import com.soccermanager.common.enums.ModoJuegoEnum;

import java.util.concurrent.locks.ReentrantLock;

/**
 * Coordinador de sesión y sala multijugador.
 * Gestiona la selección de modo (Solo vs 2 Jugadores) y la edición paralela de estrategias.
 * La simulación avanza de forma directa: cualquier DT puede simular la siguiente jornada
 * del torneo sin depender de la confirmación del otro jugador.
 */
public class GestorModoYSala {

    private final ReentrantLock lock;
    private final TemporizadorJornada temporizador;

    private ModoJuegoEnum modoActivo;
    private EstadoSalaEnum estadoSala;

    // DT 1
    private String usuarioDT1;
    private String clubIdDT1;
    private String clubNombreDT1;
    private boolean dt1Listo;
    private PlanDeJuegoDTO planDT1;

    // DT 2
    private String usuarioDT2;
    private String clubIdDT2;
    private String clubNombreDT2;
    private boolean dt2Listo;
    private PlanDeJuegoDTO planDT2;

    private String quienDisparoTimer;
    private String mensajeSala;
    private final java.util.Map<String, PlanDeJuegoDTO> planesPorClub = new java.util.concurrent.ConcurrentHashMap<>();

    public GestorModoYSala() {
        this(new TemporizadorJornada());
    }

    public GestorModoYSala(TemporizadorJornada temporizador) {
        this.lock = new ReentrantLock();
        this.temporizador = temporizador;
        this.modoActivo = ModoJuegoEnum.SOLO;
        this.estadoSala = EstadoSalaEnum.EN_PLANIFICACION;
        this.mensajeSala = "Sala lista en Modo Individual.";
    }

    public void configurarModo(ModoJuegoEnum nuevoModo) {
        lock.lock();
        try {
            this.modoActivo = nuevoModo;
            if (nuevoModo == ModoJuegoEnum.DOS_JUGADORES) {
                this.estadoSala = (usuarioDT1 != null && usuarioDT2 != null)
                        ? EstadoSalaEnum.EN_PLANIFICACION
                        : EstadoSalaEnum.ESPERANDO_JUGADORES;
                this.mensajeSala = "Modo 2 Jugadores activo: Ambos pueden editar tácticas en paralelo.";
            } else {
                this.estadoSala = EstadoSalaEnum.EN_PLANIFICACION;
                this.mensajeSala = "Modo Individual activo (vs IA).";
            }
        } finally {
            lock.unlock();
        }
    }

    public void conectarDT(int numeroDT, String usuario, String clubId, String clubNombre) {
        lock.lock();
        try {
            if (numeroDT == 1) {
                this.usuarioDT1 = usuario;
                this.clubIdDT1 = clubId;
                this.clubNombreDT1 = clubNombre;
            } else if (numeroDT == 2) {
                this.usuarioDT2 = usuario;
                this.clubIdDT2 = clubId;
                this.clubNombreDT2 = clubNombre;
            }

            if (modoActivo == ModoJuegoEnum.DOS_JUGADORES) {
                if (usuarioDT1 != null && usuarioDT2 != null) {
                    this.estadoSala = EstadoSalaEnum.EN_PLANIFICACION;
                    this.mensajeSala = "¡Ambos DTs conectados! Diseñen sus alineaciones en paralelo.";
                } else {
                    this.estadoSala = EstadoSalaEnum.ESPERANDO_JUGADORES;
                    this.mensajeSala = "Esperando que el segundo DT inicie sesión...";
                }
            }
        } finally {
            lock.unlock();
        }
    }

    public void guardarPlanTactico(String usuario, PlanDeJuegoDTO plan) {
        lock.lock();
        try {
            if (usuario != null && usuario.equalsIgnoreCase(usuarioDT1)) {
                this.planDT1 = plan;
            } else if (usuario != null && usuario.equalsIgnoreCase(usuarioDT2)) {
                this.planDT2 = plan;
            }
            if (plan != null && plan.getClubId() != null) {
                planesPorClub.put(plan.getClubId(), plan);
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Simula la siguiente jornada del torneo.
     * Tanto en modo individual como en 2 jugadores basta un DT para avanzar: el objetivo
     * es completar el calendario completo, no enfrentar a los dos DTs entre sí.
     * Se permite invocar el método desde FINALIZADA para continuar con la fecha siguiente.
     */
    public void solicitarSimulacion(String usuario, Runnable onSimularJornada) {
        lock.lock();
        try {
            if (estadoSala == EstadoSalaEnum.SIMULANDO) {
                return;
            }

            temporizador.cancelar();
            quienDisparoTimer = null;
            dt1Listo = true;
            dt2Listo = true;
            estadoSala = EstadoSalaEnum.SIMULANDO;
            mensajeSala = "Simulando la siguiente jornada del torneo...";
            ejecutarSimulacionSegura(onSimularJornada);
        } finally {
            lock.unlock();
        }
    }

    /** Permite al API ajustar el mensaje según el estado del calendario (última jornada, etc.). */
    public void establecerMensaje(String mensaje) {
        lock.lock();
        try {
            this.mensajeSala = mensaje;
        } finally {
            lock.unlock();
        }
    }

    private void ejecutarSimulacionSegura(Runnable onSimularJornada) {
        try {
            if (onSimularJornada != null) {
                onSimularJornada.run();
            }
        } finally {
            estadoSala = EstadoSalaEnum.FINALIZADA;
            mensajeSala = "Jornada simulada. Marcadores y posiciones actualizados; ya puedes simular la siguiente fecha.";
        }
    }

    public void resetearSalaParaNuevaJornada() {
        lock.lock();
        try {
            temporizador.cancelar();
            this.dt1Listo = false;
            this.dt2Listo = false;
            this.planDT1 = null;
            this.planDT2 = null;
            this.quienDisparoTimer = null;
            this.estadoSala = EstadoSalaEnum.EN_PLANIFICACION;
            this.mensajeSala = "Nueva jornada habilitada. Diseñen sus planes de juego.";
        } finally {
            lock.unlock();
        }
    }

    /**
     * Retorna el DTO de estado en vivo de la sala para el cliente.
     */
    public SalaEstadoDTO getEstadoSala() {
        lock.lock();
        try {
            SalaEstadoDTO dto = new SalaEstadoDTO();
            dto.setModoActivo(this.modoActivo);
            dto.setEstadoSala(this.estadoSala);
            dto.setDt1Conectado(this.usuarioDT1 != null);
            dto.setDt2Conectado(this.usuarioDT2 != null);
            dto.setNombreDt1(this.usuarioDT1);
            dto.setNombreDt2(this.usuarioDT2);
            dto.setClubDt1(this.clubNombreDT1);
            dto.setClubDt2(this.clubNombreDT2);
            dto.setDt1Listo(this.dt1Listo);
            dto.setDt2Listo(this.dt2Listo);
            dto.setSegundosRestantes(temporizador.isActivo() ? temporizador.getSegundosRestantes() : 0);
            dto.setQuienDisparoTimer(this.quienDisparoTimer);
            dto.setMensaje(this.mensajeSala);
            return dto;
        } finally {
            lock.unlock();
        }
    }

    public PlanDeJuegoDTO obtenerPlanPorClub(String clubId) {
        if (clubId == null) return null;
        return planesPorClub.get(clubId);
    }

    public String getClubIdDT1() { return clubIdDT1; }
    public String getClubIdDT2() { return clubIdDT2; }
    public PlanDeJuegoDTO getPlanDT1() { return planDT1; }
    public PlanDeJuegoDTO getPlanDT2() { return planDT2; }
    public TemporizadorJornada getTemporizador() { return temporizador; }
}
