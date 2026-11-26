package com.soccermanager.client.ui;

import com.soccermanager.client.builders.PlanDeJuegoBuilder;
import com.soccermanager.client.network.MotorConexion;
import com.soccermanager.common.dto.CalendarioDTO;
import com.soccermanager.common.dto.JugadorDTO;
import com.soccermanager.common.dto.PlanDeJuegoDTO;
import com.soccermanager.common.dto.SalaEstadoDTO;
import com.soccermanager.common.dto.SesionDTO;
import com.soccermanager.common.enums.EstadoSalaEnum;
import com.soccermanager.common.enums.EstrategiaEnum;
import com.soccermanager.common.enums.FormacionEnum;
import com.soccermanager.common.enums.PosicionEnum;

import javax.swing.*;
import javax.swing.border.LineBorder;
import javax.swing.border.TitledBorder;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;

/**
 * Pizarra táctica del cliente. Los titulares se colocan en casillas fijas
 * según la formación elegida; el usuario puede arrastrar futbolistas entre
 * casillas compatibles y el banquillo para intercambiarlos.
 */
public class PanelPizarra extends JPanel {

    // El DnD transmite el id del futbolista como texto; evita problemas con flavors de clases internas.

    private static final int ANCHO_SLOT = 82;
    private static final int ALTO_SLOT = 66;
    private static final int CAMPO_BASE_ANCHO = 800;
    private static final int CAMPO_BASE_ALTO = 480;

    private final MotorConexion conexion;
    private final SesionDTO sesion;
    private final PlanDeJuegoBuilder builder;

    private JPanel panelCampo;
    private JPanel panelSuplentes;
    private JComboBox<FormacionEnum> comboFormacion;
    private JComboBox<EstrategiaEnum> comboEstrategia;
    private JComboBox<JugadorDTO> comboSuplentes;
    private JComboBox<JugadorDTO> comboTitulares;
    private JButton btnSimular;
    private JLabel lblInfoTitulares;
    private JLabel lblClubInfo;
    private JLabel lblAlertaCountdown;
    private javax.swing.Timer timerPollingSala;

    private final List<SlotCampoPanel> slotsCampo = new ArrayList<>();
    private final Map<String, JugadorCampoPanel> jugadoresPorId = new HashMap<>();
    private JugadorCampoPanel jugadorArrastrado = null;
    private Runnable alMostrarResultados;

    public PanelPizarra(MotorConexion conexion, SesionDTO sesion) {
        this.conexion = conexion;
        this.sesion = sesion;
        this.builder = new PlanDeJuegoBuilder();
        inicializarComponentes();
        inicializarAlineacion();
        actualizarEstadoBotonSimular();
        iniciarPollingSala();
    }

    public void setAlMostrarResultados(Runnable alMostrarResultados) {
        this.alMostrarResultados = alMostrarResultados;
    }

    /** Definición inmutable de una casilla del campo. */
    private record SlotDef(PosicionEnum posicion, String etiqueta, int x, int y) {
    }

    private static SlotDef slot(PosicionEnum posicion, String etiqueta, int centroX, int centroY) {
        return new SlotDef(posicion, etiqueta, centroX - ANCHO_SLOT / 2, centroY - ALTO_SLOT / 2);
    }

    private class JugadorCampoPanel extends JPanel implements DragSourceListener, DragGestureListener, DropTargetListener {

        private final JLabel lblDorsal;
        private final JLabel lblNombre;
        private final JProgressBar barraEnergia;
        private final JLabel lblDisponibilidad;
        private final JugadorDTO jugador;
        private boolean esTitular;

        public JugadorCampoPanel(JugadorDTO jugador, boolean esTitular) {
            this.jugador = jugador;
            this.esTitular = esTitular;
            setLayout(new BorderLayout(1, 1));
            setPreferredSize(new Dimension(76, 50));
            setMaximumSize(new Dimension(76, 50));
            setMinimumSize(new Dimension(76, 50));

            actualizarBorde();
            setBackground(new Color(245, 245, 245));

            lblDorsal = new JLabel(String.valueOf(jugador.getDorsal()), SwingConstants.CENTER);
            lblDorsal.setFont(new Font("SansSerif", Font.BOLD, 11));
            lblDorsal.setForeground(new Color(0, 102, 204));

            lblNombre = new JLabel(jugador.getNombre(), SwingConstants.CENTER);
            lblNombre.setFont(new Font("SansSerif", Font.PLAIN, 8));
            lblNombre.setForeground(Color.DARK_GRAY);

            barraEnergia = new JProgressBar(0, 100);
            barraEnergia.setValue(jugador.getEnergia());
            barraEnergia.setForeground(colorEnergia(jugador.getEnergia()));
            barraEnergia.setBackground(new Color(225, 225, 225));
            barraEnergia.setBorderPainted(false);
            barraEnergia.setPreferredSize(new Dimension(60, 6));
            barraEnergia.setMaximumSize(new Dimension(60, 6));

            lblDisponibilidad = new JLabel(jugador.isDisponible() ? "Disponible" : "No disponible",
                    SwingConstants.CENTER);
            lblDisponibilidad.setFont(new Font("SansSerif", Font.BOLD, 8));
            lblDisponibilidad.setForeground(jugador.isDisponible()
                    ? new Color(0, 120, 0) : new Color(180, 0, 0));

            JPanel panelEstado = new JPanel(new BorderLayout(0, 1));
            panelEstado.setOpaque(false);
            panelEstado.add(barraEnergia, BorderLayout.NORTH);
            panelEstado.add(lblDisponibilidad, BorderLayout.SOUTH);

            add(lblDorsal, BorderLayout.NORTH);
            add(lblNombre, BorderLayout.CENTER);
            add(panelEstado, BorderLayout.SOUTH);

            setToolTipText(String.format("%s | Energía: %d%% | Estado: %s",
                    jugador.getNombre(), jugador.getEnergia(),
                    jugador.getEstado() != null ? jugador.getEstado().getEtiqueta() : "?"));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (e.getClickCount() == 2) {
                        if (esTitular) {
                            enviarASuplentes(JugadorCampoPanel.this);
                        } else {
                            ingresarAlCampo(JugadorCampoPanel.this);
                        }
                    }
                }
            });

            DragSource dragSource = DragSource.getDefaultDragSource();
            dragSource.createDefaultDragGestureRecognizer(this, DnDConstants.ACTION_MOVE, this);
            new DropTarget(this, this);
        }

        private void actualizarBorde() {
            Color bordeColor;
            if (!jugador.isDisponible()) {
                bordeColor = new Color(204, 0, 0);
            } else if (esTitular) {
                bordeColor = new Color(0, 153, 0);
            } else {
                bordeColor = new Color(102, 102, 102);
            }
            setBorder(new LineBorder(bordeColor, 2, true));
        }

        public JugadorDTO getJugador() {
            return jugador;
        }

        public boolean isEsTitular() {
            return esTitular;
        }

        public void setEsTitular(boolean esTitular) {
            this.esTitular = esTitular;
            actualizarBorde();
        }

        @Override
        public void dragGestureRecognized(DragGestureEvent dge) {
            jugadorArrastrado = this;
            dge.startDrag(DragSource.DefaultMoveDrop, getTransferable(), this);
        }

        @Override
        public void dragEnter(DragSourceDragEvent dsde) {
        }

        @Override
        public void dragOver(DragSourceDragEvent dsde) {
        }

        @Override
        public void dragDropEnd(DragSourceDropEvent dsde) {
            jugadorArrastrado = null;
        }

        @Override
        public void dragExit(DragSourceEvent dse) {
        }

        @Override
        public void dropActionChanged(DragSourceDragEvent dsde) {
        }

        @Override
        public void dragEnter(DropTargetDragEvent dtde) {
            dtde.acceptDrag(DnDConstants.ACTION_MOVE);
            setBackground(new Color(220, 240, 220));
        }

        @Override
        public void dragOver(DropTargetDragEvent dtde) {
        }

        @Override
        public void dropActionChanged(DropTargetDragEvent dtde) {
        }

        @Override
        public void dragExit(DropTargetEvent dte) {
            setBackground(new Color(245, 245, 245));
        }

        @Override
        public void drop(DropTargetDropEvent dtde) {
            try {
                dtde.acceptDrop(DnDConstants.ACTION_MOVE);
                Object datos = dtde.getTransferable().getTransferData(DataFlavor.stringFlavor);
                JugadorCampoPanel origen = jugadoresPorId.get(String.valueOf(datos));
                if (origen != null && origen != this) {
                    moverJugador(origen, this);
                }
                dtde.dropComplete(true);
            } catch (Exception ex) {
                dtde.dropComplete(false);
            } finally {
                setBackground(new Color(245, 245, 245));
            }
        }

        public Transferable getTransferable() {
            return new StringSelection(jugador.getIdJugador());
        }
    }

    /** Casilla fija del campo: sólo acepta jugadores de su línea táctica. */
    private class SlotCampoPanel extends JPanel implements DropTargetListener {

        private final PosicionEnum posicion;
        private final String etiqueta;
        private final int xBase;
        private final int yBase;
        private JugadorCampoPanel jugador;

        SlotCampoPanel(SlotDef def) {
            this.posicion = def.posicion();
            this.etiqueta = def.etiqueta();
            this.xBase = def.x();
            this.yBase = def.y();

            setLayout(new BorderLayout(0, 2));
            setOpaque(false);
            setBorder(BorderFactory.createDashedBorder(new Color(255, 255, 255, 160), 2, 2));

            JLabel lblEtiqueta = new JLabel(etiqueta, SwingConstants.CENTER);
            lblEtiqueta.setFont(new Font("SansSerif", Font.BOLD, 10));
            lblEtiqueta.setForeground(Color.WHITE);
            add(lblEtiqueta, BorderLayout.NORTH);

            new DropTarget(this, this);
        }

        void recolocar(int ancho, int alto) {
            int x = (int) Math.round(xBase * ancho / (double) CAMPO_BASE_ANCHO);
            int y = (int) Math.round(yBase * alto / (double) CAMPO_BASE_ALTO);
            x = Math.max(2, Math.min(ancho - ANCHO_SLOT - 2, x));
            y = Math.max(2, Math.min(alto - ALTO_SLOT - 2, y));
            setBounds(x, y, ANCHO_SLOT, ALTO_SLOT);
        }

        boolean acepta(JugadorDTO dto) {
            return dto != null && dto.getPosicion() == posicion;
        }

        JugadorCampoPanel getJugador() {
            return jugador;
        }

        void setJugador(JugadorCampoPanel nuevo) {
            if (this.jugador == nuevo) {
                return;
            }
            if (this.jugador != null) {
                remove(this.jugador);
            }
            this.jugador = nuevo;
            if (nuevo != null) {
                nuevo.setEsTitular(true);
                add(nuevo, BorderLayout.CENTER);
            }
            revalidate();
            repaint();
        }

        @Override
        public void dragEnter(DropTargetDragEvent dtde) {
            dtde.acceptDrag(DnDConstants.ACTION_MOVE);
            setBorder(BorderFactory.createDashedBorder(new Color(255, 235, 150), 2, 2));
        }

        @Override
        public void dragOver(DropTargetDragEvent dtde) {
        }

        @Override
        public void dropActionChanged(DropTargetDragEvent dtde) {
        }

        @Override
        public void dragExit(DropTargetEvent dte) {
            setBorder(BorderFactory.createDashedBorder(new Color(255, 255, 255, 160), 2, 2));
        }

        @Override
        public void drop(DropTargetDropEvent dtde) {
            try {
                dtde.acceptDrop(DnDConstants.ACTION_MOVE);
                Object datos = dtde.getTransferable().getTransferData(DataFlavor.stringFlavor);
                JugadorCampoPanel origen = jugadoresPorId.get(String.valueOf(datos));
                if (origen != null) {
                    moverJugador(origen, this);
                }
                dtde.dropComplete(true);
            } catch (Exception ex) {
                dtde.dropComplete(false);
            } finally {
                dragExit(null);
            }
        }
    }

    private void inicializarComponentes() {
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel panelEncabezado = new JPanel(new BorderLayout());
        TitledBorder tituloEncabezado = BorderFactory.createTitledBorder("Pizarra Táctica - " + sesion.getNombreClub());
        tituloEncabezado.setTitleColor(new Color(0, 102, 204));
        panelEncabezado.setBorder(tituloEncabezado);
        lblClubInfo = new JLabel("Club: " + sesion.getNombreClub());
        lblClubInfo.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblClubInfo.setForeground(new Color(0, 102, 204));
        panelEncabezado.add(lblClubInfo, BorderLayout.WEST);

        btnSimular = new JButton("Simular Jornada");
        btnSimular.setBackground(new Color(0, 153, 0));
        btnSimular.setForeground(Color.WHITE);
        btnSimular.setFont(new Font("SansSerif", Font.BOLD, 14));
        btnSimular.setOpaque(true);
        btnSimular.setBorderPainted(false);
        btnSimular.setFocusPainted(false);
        btnSimular.addActionListener(e -> confirmarYSimular());
        panelEncabezado.add(btnSimular, BorderLayout.EAST);

        lblAlertaCountdown = new JLabel("⏳ Temporizador en Sala", SwingConstants.CENTER);
        lblAlertaCountdown.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblAlertaCountdown.setOpaque(true);
        lblAlertaCountdown.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        lblAlertaCountdown.setVisible(false);

        JPanel panelNorteCompuesto = new JPanel(new BorderLayout(5, 5));
        panelNorteCompuesto.add(panelEncabezado, BorderLayout.NORTH);
        panelNorteCompuesto.add(lblAlertaCountdown, BorderLayout.SOUTH);

        add(panelNorteCompuesto, BorderLayout.NORTH);

        JPanel panelCentral = new JPanel(new BorderLayout(10, 10));

        panelCampo = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                g2.setColor(new Color(34, 139, 34));
                g2.fillRect(0, 0, getWidth(), getHeight());

                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(2));
                g2.drawRect(10, 10, getWidth() - 20, getHeight() - 20);
                g2.drawLine(getWidth() / 2, 10, getWidth() / 2, getHeight() - 10);

                int centroX = getWidth() / 2;
                int centroY = getHeight() / 2;
                int radio = 70;
                g2.drawOval(centroX - radio, centroY - radio, radio * 2, radio * 2);
                g2.fillOval(centroX - 3, centroY - 3, 6, 6);

                int areaAncho = 140;
                int areaAlto = 220;
                g2.drawRect(10, centroY - areaAlto / 2, areaAncho, areaAlto);
                g2.drawRect(getWidth() - 10 - areaAncho, centroY - areaAlto / 2, areaAncho, areaAlto);

                int metaAncho = 55;
                int metaAlto = 110;
                g2.drawRect(10, centroY - metaAlto / 2, metaAncho, metaAlto);
                g2.drawRect(getWidth() - 10 - metaAncho, centroY - metaAlto / 2, metaAncho, metaAlto);

                g2.setColor(new Color(200, 200, 200));
                g2.drawLine(10, centroY - metaAlto / 2, 10, centroY + metaAlto / 2);
                g2.drawLine(getWidth() - 10, centroY - metaAlto / 2, getWidth() - 10, centroY + metaAlto / 2);
            }
        };
        panelCampo.setName("panelCampo");
        panelCampo.setPreferredSize(new Dimension(800, 480));
        panelCampo.setMinimumSize(new Dimension(600, 400));
        panelCampo.setLayout(null);
        TitledBorder tituloCampo = BorderFactory.createTitledBorder("Campo de Fútbol - Titulares");
        tituloCampo.setTitleColor(Color.WHITE);
        panelCampo.setBorder(tituloCampo);
        panelCampo.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                recolocarSlots();
            }
        });
        panelCentral.add(panelCampo, BorderLayout.CENTER);

        panelSuplentes = new JPanel(new GridLayout(0, 1, 0, 5));
        panelSuplentes.setName("panelSuplentes");
        panelSuplentes.setPreferredSize(new Dimension(220, 480));
        TitledBorder tituloSuplentes = BorderFactory.createTitledBorder("Suplentes");
        tituloSuplentes.setTitleColor(new Color(0, 102, 204));
        panelSuplentes.setBorder(tituloSuplentes);
        panelSuplentes.setBackground(new Color(250, 250, 250));
        new DropTarget(panelSuplentes, new DropTargetAdapter() {
            @Override
            public void dragEnter(DropTargetDragEvent dtde) {
                dtde.acceptDrag(DnDConstants.ACTION_MOVE);
            }

            @Override
            public void drop(DropTargetDropEvent dtde) {
                try {
                    dtde.acceptDrop(DnDConstants.ACTION_MOVE);
                    Object datos = dtde.getTransferable().getTransferData(DataFlavor.stringFlavor);
                    JugadorCampoPanel origen = jugadoresPorId.get(String.valueOf(datos));
                    if (origen != null) {
                        moverJugador(origen, panelSuplentes);
                    }
                    dtde.dropComplete(true);
                } catch (Exception ex) {
                    dtde.dropComplete(false);
                }
            }
        });

        JScrollPane scrollSuplentes = new JScrollPane(panelSuplentes);
        scrollSuplentes.setPreferredSize(new Dimension(240, 480));
        panelCentral.add(scrollSuplentes, BorderLayout.EAST);

        add(panelCentral, BorderLayout.CENTER);

        JPanel panelControles = new JPanel();
        panelControles.setLayout(new BoxLayout(panelControles, BoxLayout.Y_AXIS));
        TitledBorder tituloControles = BorderFactory.createTitledBorder("Configuración");
        tituloControles.setTitleColor(new Color(0, 102, 204));
        panelControles.setBorder(tituloControles);

        JPanel fila1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 15, 5));
        fila1.add(new JLabel("Formación:"));
        fila1.add(comboFormacion = new JComboBox<>(FormacionEnum.values()));
        comboFormacion.setSelectedItem(FormacionEnum.F_4_4_2);
        comboFormacion.addActionListener(e -> actualizarFormacion());

        fila1.add(Box.createHorizontalStrut(20));
        fila1.add(new JLabel("Estrategia:"));
        fila1.add(comboEstrategia = new JComboBox<>(EstrategiaEnum.values()));
        comboEstrategia.setSelectedItem(EstrategiaEnum.POSESION);
        comboEstrategia.addActionListener(e -> actualizarEstrategia());

        panelControles.add(fila1);

        JPanel fila2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 5));
        fila2.add(new JLabel("Ingresar suplente:"));
        comboSuplentes = new JComboBox<>();
        comboSuplentes.setRenderer(rendererJugadores());
        fila2.add(comboSuplentes);
        JButton btnIngresar = new JButton("Ingresar al campo");
        btnIngresar.addActionListener(e -> ingresarSeleccionadoDesdeBanca());
        fila2.add(btnIngresar);

        fila2.add(Box.createHorizontalStrut(12));
        fila2.add(new JLabel("Enviar a banca:"));
        comboTitulares = new JComboBox<>();
        comboTitulares.setRenderer(rendererJugadores());
        fila2.add(comboTitulares);
        JButton btnBanca = new JButton("Quitar del campo");
        btnBanca.addActionListener(e -> enviarSeleccionadoASuplentes());
        fila2.add(btnBanca);
        panelControles.add(fila2);

        lblInfoTitulares = new JLabel("Titulares: 0/11 | Suplentes: 0");
        lblInfoTitulares.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblInfoTitulares.setForeground(new Color(0, 102, 204));
        panelControles.add(lblInfoTitulares);

        add(panelControles, BorderLayout.SOUTH);
    }

    private void inicializarAlineacion() {
        try {
            List<JugadorDTO> plantilla = conexion.obtenerPlantilla(sesion.getClubId());
            builder.setClub(sesion.getClubId(), sesion.getNombreClub());
            builder.setFormacion(FormacionEnum.F_4_4_2);
            builder.setEstrategia(EstrategiaEnum.POSESION);
            builder.limpiarTitulares();

            alinearPorPosicion(plantilla, PosicionEnum.PORTERO, 1);
            alinearPorPosicion(plantilla, PosicionEnum.DEFENSA, 4);
            alinearPorPosicion(plantilla, PosicionEnum.MEDIOCAMPISTA, 4);
            alinearPorPosicion(plantilla, PosicionEnum.DELANTERO, 2);

            actualizarCampo();
        } catch (Exception e) {
            lblClubInfo.setText("Error al cargar plantilla: " + e.getMessage());
        }
    }

    private void alinearPorPosicion(List<JugadorDTO> plantilla, PosicionEnum pos, int requeridos) {
        int count = 0;
        for (JugadorDTO j : plantilla) {
            if (count >= requeridos) break;
            if (j.getPosicion() == pos && j.isDisponible()) {
                builder.agregarTitular(j);
                count++;
            }
        }
    }

    private void actualizarFormacion() {
        if (!slotsCampo.isEmpty()) {
            sincronizarTitularesDesdeCampo();
        }
        FormacionEnum formacion = (FormacionEnum) comboFormacion.getSelectedItem();
        builder.setFormacion(formacion);

        List<JugadorDTO> titulares = new ArrayList<>(builder.getTitularesActuales());
        builder.limpiarTitulares();

        titulares.sort(Comparator.comparingInt(j -> j.getPosicion().ordinal()));

        int porteros = 0, defensas = 0, medios = 0, delanteros = 0;
        for (JugadorDTO j : titulares) {
            switch (j.getPosicion()) {
                case PORTERO:
                    if (porteros < formacion.getPorteros()) {
                        builder.agregarTitular(j);
                        porteros++;
                    }
                    break;
                case DEFENSA:
                    if (defensas < formacion.getDefensas()) {
                        builder.agregarTitular(j);
                        defensas++;
                    }
                    break;
                case MEDIOCAMPISTA:
                    if (medios < formacion.getMediocampistas()) {
                        builder.agregarTitular(j);
                        medios++;
                    }
                    break;
                case DELANTERO:
                    if (delanteros < formacion.getDelanteros()) {
                        builder.agregarTitular(j);
                        delanteros++;
                    }
                    break;
            }
        }

        List<JugadorDTO> plantilla;
        try {
            plantilla = conexion.obtenerPlantilla(sesion.getClubId());
        } catch (Exception e) {
            plantilla = new ArrayList<>();
        }

        List<JugadorDTO> yaAlineados = builder.getTitularesActuales();
        for (JugadorDTO suplente : plantilla) {
            if (yaAlineados.stream().anyMatch(t -> t.getIdJugador().equalsIgnoreCase(suplente.getIdJugador()))) {
                continue;
            }
            if (!suplente.isDisponible()) continue;

            if (suplente.getPosicion() == PosicionEnum.PORTERO && porteros < formacion.getPorteros()) {
                builder.agregarTitular(suplente);
                porteros++;
            } else if (suplente.getPosicion() == PosicionEnum.DEFENSA && defensas < formacion.getDefensas()) {
                builder.agregarTitular(suplente);
                defensas++;
            } else if (suplente.getPosicion() == PosicionEnum.MEDIOCAMPISTA && medios < formacion.getMediocampistas()) {
                builder.agregarTitular(suplente);
                medios++;
            } else if (suplente.getPosicion() == PosicionEnum.DELANTERO && delanteros < formacion.getDelanteros()) {
                builder.agregarTitular(suplente);
                delanteros++;
            }
        }

        actualizarCampo();
    }

    private void actualizarEstrategia() {
        EstrategiaEnum estrategia = (EstrategiaEnum) comboEstrategia.getSelectedItem();
        builder.setEstrategia(estrategia);
        actualizarContador();
    }

    /** Devuelve las casillas fijas correspondientes al esquema táctico. */
    private List<SlotDef> definirSlots(FormacionEnum formacion) {
        List<SlotDef> slots = new ArrayList<>();
        slots.add(slot(PosicionEnum.PORTERO, "POR", 60, 240));

        switch (formacion) {
            case F_4_4_2 -> {
                agregarDefensa4(slots);
                agregarMedio4(slots);
                agregarDelanteros2(slots);
            }
            case F_4_3_3 -> {
                agregarDefensa4(slots);
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MC", 390, 100));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MC", 460, 240));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MC", 390, 380));
                slots.add(slot(PosicionEnum.DELANTERO, "ED", 700, 100));
                slots.add(slot(PosicionEnum.DELANTERO, "DC", 720, 240));
                slots.add(slot(PosicionEnum.DELANTERO, "EI", 700, 380));
            }
            case F_3_5_2 -> {
                slots.add(slot(PosicionEnum.DEFENSA, "DFC", 150, 100));
                slots.add(slot(PosicionEnum.DEFENSA, "DFC", 190, 240));
                slots.add(slot(PosicionEnum.DEFENSA, "DFC", 150, 380));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MC", 340, 70));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MCD", 430, 150));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MC", 470, 240));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MCD", 430, 330));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MC", 340, 410));
                agregarDelanteros2(slots);
            }
            case F_5_3_2 -> {
                slots.add(slot(PosicionEnum.DEFENSA, "LWB", 130, 70));
                slots.add(slot(PosicionEnum.DEFENSA, "CB", 160, 155));
                slots.add(slot(PosicionEnum.DEFENSA, "CB", 190, 240));
                slots.add(slot(PosicionEnum.DEFENSA, "CB", 160, 325));
                slots.add(slot(PosicionEnum.DEFENSA, "RWB", 130, 410));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "CM", 400, 90));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "CM", 450, 240));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "CM", 400, 390));
                agregarDelanteros2(slots);
            }
            case F_4_2_3_1 -> {
                agregarDefensa4(slots);
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "CDM", 330, 170));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "CDM", 330, 310));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "CAM", 520, 90));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "CAM", 560, 240));
                slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "CAM", 520, 390));
                slots.add(slot(PosicionEnum.DELANTERO, "ST", 720, 240));
            }
        }
        return slots;
    }

    private void agregarDefensa4(List<SlotDef> slots) {
        slots.add(slot(PosicionEnum.DEFENSA, "LD", 100, 120));
        slots.add(slot(PosicionEnum.DEFENSA, "DFC", 220, 80));
        slots.add(slot(PosicionEnum.DEFENSA, "DFC", 220, 400));
        slots.add(slot(PosicionEnum.DEFENSA, "LE", 100, 360));
    }

    private void agregarMedio4(List<SlotDef> slots) {
        slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MCD", 350, 140));
        slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MC", 470, 100));
        slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MC", 470, 380));
        slots.add(slot(PosicionEnum.MEDIOCAMPISTA, "MCD", 350, 340));
    }

    private void agregarDelanteros2(List<SlotDef> slots) {
        slots.add(slot(PosicionEnum.DELANTERO, "ED", 700, 180));
        slots.add(slot(PosicionEnum.DELANTERO, "DC", 700, 300));
    }

    private void actualizarCampo() {
        if (!slotsCampo.isEmpty()) {
            sincronizarTitularesDesdeCampo();
        }

        panelCampo.removeAll();
        panelSuplentes.removeAll();
        slotsCampo.clear();
        jugadoresPorId.clear();

        List<JugadorDTO> titulares = builder.getTitularesActuales();
        List<JugadorDTO> plantilla;
        try {
            plantilla = conexion.obtenerPlantilla(sesion.getClubId());
        } catch (Exception e) {
            plantilla = new ArrayList<>();
        }
        refrescarTitularesConPlantilla(plantilla);
        titulares = builder.getTitularesActuales();

        Map<PosicionEnum, Queue<JugadorDTO>> porPosicion = new EnumMap<>(PosicionEnum.class);
        for (PosicionEnum pos : PosicionEnum.values()) {
            porPosicion.put(pos, new ArrayDeque<>());
        }
        for (JugadorDTO j : titulares) {
            porPosicion.get(j.getPosicion()).add(j);
        }

        int ancho = panelCampo.getWidth() > 0 ? panelCampo.getWidth() : CAMPO_BASE_ANCHO;
        int alto = panelCampo.getHeight() > 0 ? panelCampo.getHeight() : CAMPO_BASE_ALTO;

        for (SlotDef def : definirSlots(builder.getFormacion())) {
            SlotCampoPanel slot = new SlotCampoPanel(def);
            slot.recolocar(ancho, alto);
            JugadorDTO jugador = porPosicion.get(def.posicion()).poll();
            if (jugador != null) {
                JugadorCampoPanel panelJugador = new JugadorCampoPanel(jugador, true);
                jugadoresPorId.put(jugador.getIdJugador(), panelJugador);
                slot.setJugador(panelJugador);
            }
            panelCampo.add(slot);
            slotsCampo.add(slot);
        }

        for (JugadorDTO j : plantilla) {
            boolean esTitular = titulares.stream().anyMatch(t -> t.getIdJugador().equals(j.getIdJugador()));
            if (!esTitular) {
                JugadorCampoPanel panelJugador = new JugadorCampoPanel(j, false);
                jugadoresPorId.put(j.getIdJugador(), panelJugador);
                panelSuplentes.add(panelJugador);
            }
        }

        actualizarCombos(titulares, plantilla);
        actualizarContador();

        panelCampo.revalidate();
        panelCampo.repaint();
        panelSuplentes.revalidate();
        panelSuplentes.repaint();
    }

    /**
     * Tras una jornada el servidor actualiza energía, lesiones y sanciones.
     * Sustituye los DTOs en caché por los valores vigentes y reemplaza al titular
     * que ya no esté disponible por el mejor suplente de su misma línea.
     */
    private void refrescarTitularesConPlantilla(List<JugadorDTO> plantilla) {
        if (plantilla.isEmpty()) return;

        List<JugadorDTO> actuales = builder.getTitularesActuales();
        Set<String> usados = new java.util.HashSet<>();
        builder.limpiarTitulares();

        for (JugadorDTO titular : actuales) {
            JugadorDTO fresco = plantilla.stream()
                    .filter(j -> j.getIdJugador().equalsIgnoreCase(titular.getIdJugador()))
                    .findFirst().orElse(titular);

            if (!fresco.isDisponible()) {
                fresco = plantilla.stream()
                        .filter(j -> j.getPosicion() == titular.getPosicion()
                                && j.isDisponible()
                                && !usados.contains(j.getIdJugador())
                                && actuales.stream().noneMatch(
                                        a -> a.getIdJugador().equalsIgnoreCase(j.getIdJugador())))
                        .max(Comparator.comparingDouble(JugadorDTO::getMediaGeneral))
                        .orElse(fresco);
            }

            if (fresco.isDisponible() && usados.add(fresco.getIdJugador())) {
                builder.agregarTitular(fresco);
            }
        }
    }

    private void actualizarCombos(List<JugadorDTO> titulares, List<JugadorDTO> plantilla) {
        if (comboSuplentes == null || comboTitulares == null) return;

        JugadorDTO suplenteSeleccionado = (JugadorDTO) comboSuplentes.getSelectedItem();
        JugadorDTO titularSeleccionado = (JugadorDTO) comboTitulares.getSelectedItem();

        comboSuplentes.removeAllItems();
        comboTitulares.removeAllItems();

        for (JugadorDTO j : plantilla) {
            boolean esTitular = titulares.stream()
                    .anyMatch(t -> t.getIdJugador().equalsIgnoreCase(j.getIdJugador()));
            if (esTitular) {
                comboTitulares.addItem(j);
            } else {
                comboSuplentes.addItem(j);
            }
        }

        seleccionarPorId(comboSuplentes, suplenteSeleccionado);
        seleccionarPorId(comboTitulares, titularSeleccionado);
    }

    private void seleccionarPorId(JComboBox<JugadorDTO> combo, JugadorDTO dto) {
        if (dto == null) return;
        for (int i = 0; i < combo.getItemCount(); i++) {
            JugadorDTO item = combo.getItemAt(i);
            if (item != null && Objects.equals(item.getIdJugador(), dto.getIdJugador())) {
                combo.setSelectedIndex(i);
                return;
            }
        }
    }

    private void recolocarSlots() {
        int ancho = panelCampo.getWidth();
        int alto = panelCampo.getHeight();
        if (ancho <= 0 || alto <= 0) return;
        for (SlotCampoPanel slot : slotsCampo) {
            slot.recolocar(ancho, alto);
        }
        panelCampo.revalidate();
        panelCampo.repaint();
    }

    private void actualizarContador() {
        int titulares = 0;
        for (SlotCampoPanel slot : slotsCampo) {
            if (slot.getJugador() != null) titulares++;
        }
        int suplentes = panelSuplentes.getComponentCount();
        lblInfoTitulares.setText(
                "Titulares: " + titulares + "/11 | " +
                        "Suplentes: " + suplentes + " | " +
                        "Formación: " + builder.getFormacion().getEtiqueta() + " | " +
                        "Estrategia: " + builder.getEstrategia().getNombre() +
                        " | Doble clic o arrastre para cambiar; use los controles para ingresar suplentes"
        );
    }

    private static Color colorEnergia(int energia) {
        if (energia >= 70) return new Color(0, 153, 0);
        if (energia >= 40) return new Color(230, 170, 0);
        return new Color(200, 0, 0);
    }

    private DefaultListCellRenderer rendererJugadores() {
        return new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                Component c = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof JugadorDTO j) {
                    setText(String.format("#%d %s (%s) - %d%%", j.getDorsal(), j.getNombre(),
                            j.getPosicion().getAbreviatura(), j.getEnergia()));
                }
                return c;
            }
        };
    }

    /** Ingreso explícito desde la banca, alternativo al arrastre. */
    private void ingresarSeleccionadoDesdeBanca() {
        JugadorDTO dto = (JugadorDTO) comboSuplentes.getSelectedItem();
        JugadorCampoPanel panel = dto != null ? jugadoresPorId.get(dto.getIdJugador()) : null;
        if (panel == null) {
            JOptionPane.showMessageDialog(this, "Seleccione un suplente de la lista.",
                    "Sin selección", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        ingresarAlCampo(panel);
    }

    private void enviarSeleccionadoASuplentes() {
        JugadorDTO dto = (JugadorDTO) comboTitulares.getSelectedItem();
        JugadorCampoPanel panel = dto != null ? jugadoresPorId.get(dto.getIdJugador()) : null;
        if (panel == null) {
            JOptionPane.showMessageDialog(this, "Seleccione un titular de la lista.",
                    "Sin selección", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        enviarASuplentes(panel);
    }

    private void ingresarAlCampo(JugadorCampoPanel panel) {
        if (!panel.getJugador().isDisponible()) {
            JOptionPane.showMessageDialog(this,
                    panel.getJugador().getNombre() + " no está disponible (" +
                            panel.getJugador().getEstado().getEtiqueta() + ").",
                    "Jugador no disponible", JOptionPane.WARNING_MESSAGE);
            return;
        }

        SlotCampoPanel libre = null;
        SlotCampoPanel primeraCasilla = null;
        for (SlotCampoPanel slot : slotsCampo) {
            if (!slot.acepta(panel.getJugador())) continue;
            if (primeraCasilla == null) primeraCasilla = slot;
            if (slot.getJugador() == null) {
                libre = slot;
                break;
            }
        }

        SlotCampoPanel destino = libre != null ? libre : primeraCasilla;
        if (destino == null) {
            JOptionPane.showMessageDialog(this, "No hay casillas para " +
                    panel.getJugador().getPosicion().getNombre() + " en esta formación.",
                    "Sin casilla", JOptionPane.WARNING_MESSAGE);
            return;
        }

        moverJugador(panel, destino);
    }

    private void enviarASuplentes(JugadorCampoPanel panel) {
        if (panel.getParent() == panelSuplentes) return;
        moverJugador(panel, panelSuplentes);
    }

    /**
     * Mueve (o intercambia) un futbolista entre el banquillo y las casillas.
     * Una casilla sólo admite jugadores de su línea, para que la alineación
     * resultante siempre cumpla las reglas de la formación.
     */
    private void moverJugador(JugadorCampoPanel jugador, Object destinoSolicitado) {
        Container padreOrigen = jugador.getParent();
        if (padreOrigen == null) return;

        Object destino = destinoSolicitado;
        if (destino instanceof JugadorCampoPanel panelDestino) {
            destino = panelDestino.getParent();
        }

        if (destino instanceof SlotCampoPanel slotDestino) {
            if (!slotDestino.acepta(jugador.getJugador())) {
                JOptionPane.showMessageDialog(this,
                        "La casilla " + slotDestino.etiqueta + " es sólo para " +
                                slotDestino.posicion.getNombre() + ".",
                        "Posición no válida", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (padreOrigen == slotDestino) return;

            JugadorCampoPanel ocupante = slotDestino.getJugador();
            if (padreOrigen instanceof SlotCampoPanel slotOrigen) {
                slotOrigen.setJugador(ocupante);
            } else {
                panelSuplentes.remove(jugador);
                if (ocupante != null) {
                    panelSuplentes.add(ocupante);
                    ocupante.setEsTitular(false);
                }
            }
            slotDestino.setJugador(jugador);
            jugador.setEsTitular(true);
        } else if (destino == panelSuplentes) {
            if (padreOrigen == panelSuplentes) return;
            if (padreOrigen instanceof SlotCampoPanel slotOrigen) {
                slotOrigen.setJugador(null);
            }
            jugador.setEsTitular(false);
            panelSuplentes.add(jugador);
        }

        actualizarContador();
        panelSuplentes.revalidate();
        panelSuplentes.repaint();
    }

    private void sincronizarTitularesDesdeCampo() {
        builder.limpiarTitulares();
        for (SlotCampoPanel slot : slotsCampo) {
            JugadorCampoPanel panelJugador = slot.getJugador();
            if (panelJugador != null) {
                builder.agregarTitular(panelJugador.getJugador());
            }
        }
    }

    private void confirmarYSimular() {
        final PlanDeJuegoDTO plan;
        try {
            CalendarioDTO calendario = conexion.obtenerCalendario(sesion.getClubId());
            if (calendario != null && calendario.isFinalizado()) {
                JOptionPane.showMessageDialog(this,
                        "El torneo ya finalizó. No quedan jornadas por simular.",
                        "Torneo finalizado", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            sincronizarTitularesDesdeCampo();
            plan = builder.build();
        } catch (IllegalStateException | IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(),
                    "Alineación inválida", JOptionPane.WARNING_MESSAGE);
            return;
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            JOptionPane.showMessageDialog(this,
                    "No se pudo consultar el calendario: " + ex.getMessage(),
                    "Error de conexión", JOptionPane.ERROR_MESSAGE);
            return;
        }

        btnSimular.setEnabled(false);
        lblClubInfo.setText("Enviando plan y simulando la jornada...");
        String usuario = sesion.getNombreUsuario();

        SwingWorker<SalaEstadoDTO, Integer> worker = new SwingWorker<>() {
            @Override
            protected SalaEstadoDTO doInBackground() throws Exception {
                conexion.enviarPlanJuego(usuario, plan);
                SalaEstadoDTO sala = conexion.solicitarSimulacion(usuario);
                long limite = System.currentTimeMillis() + 75_000;
                while (sala.getEstadoSala() != EstadoSalaEnum.FINALIZADA) {
                    if (System.currentTimeMillis() > limite) {
                        throw new IOException("La simulación no finalizó a tiempo.");
                    }
                    publish(sala.getSegundosRestantes());
                    Thread.sleep(1000);
                    sala = conexion.consultarEstadoSala();
                }
                return sala;
            }

            @Override
            protected void process(List<Integer> chunks) {
                if (!chunks.isEmpty()) {
                    int seg = chunks.get(chunks.size() - 1);
                    lblClubInfo.setText("⏳ Cuenta regresiva en sala: " + seg + "s restantes...");
                }
            }

            @Override
            protected void done() {
                btnSimular.setEnabled(true);
                lblClubInfo.setText("Club: " + sesion.getNombreClub());
                try {
                    SalaEstadoDTO sala = get();
                    if (alMostrarResultados != null) {
                        alMostrarResultados.run();
                    }
                    Window owner = SwingUtilities.getWindowAncestor(PanelPizarra.this);
                    VentanaResultadosPartido ventana = new VentanaResultadosPartido(owner, conexion);
                    ventana.setVisible(true);
                    actualizarCampo();
                    actualizarEstadoBotonSimular();
                    lblClubInfo.setText(sala.getMensaje() != null
                            ? sala.getMensaje()
                            : "Jornada simulada. Resultados disponibles.");
                } catch (Exception ex) {
                    Throwable causa = ex.getCause() != null ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(PanelPizarra.this,
                            causa.getMessage(),
                            "No se pudo simular la jornada",
                            JOptionPane.ERROR_MESSAGE);
                }
            }
        };
        worker.execute();
    }

    private void actualizarEstadoBotonSimular() {
        try {
            CalendarioDTO calendario = conexion.obtenerCalendario(sesion.getClubId());
            if (calendario != null && calendario.isFinalizado()) {
                btnSimular.setText("🏆 Torneo Finalizado");
                btnSimular.setEnabled(false);
            } else {
                btnSimular.setText("Simular Siguiente Jornada");
                btnSimular.setEnabled(true);
            }
        } catch (Exception e) {
            btnSimular.setText("Simular Jornada");
            btnSimular.setEnabled(true);
        }
    }

    private void iniciarPollingSala() {
        timerPollingSala = new javax.swing.Timer(1000, e -> {
            try {
                CalendarioDTO calendario = conexion.obtenerCalendario(sesion.getClubId());
                lblAlertaCountdown.setVisible(true);
                if (calendario.isFinalizado()) {
                    lblAlertaCountdown.setText("🏆 Torneo finalizado: se simularon todas las jornadas.");
                    lblAlertaCountdown.setBackground(new Color(212, 237, 218));
                    lblAlertaCountdown.setForeground(new Color(21, 87, 36));
                } else {
                    lblAlertaCountdown.setText("📅 Siguiente partido: Jornada " + calendario.getJornada()
                            + " de " + calendario.getTotalJornadas() + " | "
                            + calendario.getClubNombre() + " vs " + calendario.getRivalNombre()
                            + (calendario.isEsLocal() ? " (local)" : " (visitante)"));
                    lblAlertaCountdown.setBackground(new Color(230, 240, 250));
                    lblAlertaCountdown.setForeground(new Color(0, 70, 130));
                }
                actualizarEstadoBotonSimular();
            } catch (Exception ignored) {
            }
        });
        timerPollingSala.start();
    }
}
