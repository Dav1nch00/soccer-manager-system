package com.soccermanager.client.ui;

import com.soccermanager.client.network.MotorConexion;
import com.soccermanager.common.dto.SalaEstadoDTO;
import com.soccermanager.common.enums.ModoJuegoEnum;

import javax.swing.*;
import java.awt.*;

/**
 * Diálogo interactivo para seleccionar la modalidad de simulación (Solo vs 2 Jugadores en Red).
 */
public class VentanaSelectorModo extends JDialog {

    private final MotorConexion conexion;
    private ModoJuegoEnum modoSeleccionado;
    private SalaEstadoDTO estadoSala;

    public VentanaSelectorModo(MotorConexion conexion) {
        this(null, conexion);
    }

    public VentanaSelectorModo(Window owner, MotorConexion conexion) {
        super(owner, "Seleccionar Modo de Simulación", ModalityType.APPLICATION_MODAL);
        this.conexion = conexion;
        this.modoSeleccionado = ModoJuegoEnum.SOLO;

        setSize(540, 360);
        setResizable(false);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        inicializarInterfaz();
    }

    private void inicializarInterfaz() {
        setLayout(new BorderLayout(15, 15));

        // Encabezado
        JPanel panelNorte = new JPanel(new BorderLayout());
        panelNorte.setBackground(new Color(0, 102, 204));
        panelNorte.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));

        JLabel lblTitulo = new JLabel("SELECCIÓN DE MODALIDAD DE JUEGO", SwingConstants.CENTER);
        lblTitulo.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblTitulo.setForeground(Color.WHITE);
        panelNorte.add(lblTitulo, BorderLayout.CENTER);
        add(panelNorte, BorderLayout.NORTH);

        // Panel Central con las 2 Opciones
        JPanel panelModos = new JPanel(new GridLayout(1, 2, 15, 0));
        panelModos.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));

        // Tarjeta Modo 1: Solo vs IA
        JPanel tarjetaSolo = crearTarjetaModo(
                "Modo Individual",
                "Solo vs IA",
                "<html>Dirige a tu club frente a rivales comandados por la Inteligencia Artificial.<br><br><b>Simulación inmediata</b> al confirmar tu táctica.</html>",
                new Color(0, 120, 215),
                () -> seleccionarModo(ModoJuegoEnum.SOLO)
        );

        // Tarjeta Modo 2: 2 Jugadores en Red
        JPanel tarjeta2P = crearTarjetaModo(
                "Modo Multijugador",
                "2 Jugadores (En Red)",
                "<html>Enfréntate a otro DT humano en red.<br><br>Edición táctica en paralelo y <b>temporizador competitivo de 60 segundos</b> al primer envío.</html>",
                new Color(46, 139, 87),
                () -> seleccionarModo(ModoJuegoEnum.DOS_JUGADORES)
        );

        panelModos.add(tarjetaSolo);
        panelModos.add(tarjeta2P);
        add(panelModos, BorderLayout.CENTER);

        // Barra inferior informativa
        JLabel lblInfo = new JLabel("Seleccione una opción para configurar la sala en el servidor", SwingConstants.CENTER);
        lblInfo.setFont(new Font("SansSerif", Font.ITALIC, 12));
        lblInfo.setForeground(Color.GRAY);
        lblInfo.setBorder(BorderFactory.createEmptyBorder(0, 0, 15, 0));
        add(lblInfo, BorderLayout.SOUTH);
    }

    private JPanel crearTarjetaModo(String subtitulo, String titulo, String descripcion, Color colorTema, Runnable onSeleccionar) {
        JPanel tarjeta = new JPanel(new BorderLayout(8, 8));
        tarjeta.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(colorTema, 2, true),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)
        ));
        tarjeta.setBackground(Color.WHITE);

        JPanel panelTexto = new JPanel();
        panelTexto.setLayout(new BoxLayout(panelTexto, BoxLayout.Y_AXIS));
        panelTexto.setOpaque(false);

        JLabel lblSub = new JLabel(subtitulo);
        lblSub.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblSub.setForeground(Color.GRAY);

        JLabel lblTit = new JLabel(titulo);
        lblTit.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblTit.setForeground(colorTema);

        JLabel lblDesc = new JLabel(descripcion);
        lblDesc.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblDesc.setForeground(new Color(60, 60, 60));

        panelTexto.add(lblSub);
        panelTexto.add(Box.createVerticalStrut(4));
        panelTexto.add(lblTit);
        panelTexto.add(Box.createVerticalStrut(10));
        panelTexto.add(lblDesc);

        tarjeta.add(panelTexto, BorderLayout.CENTER);

        JButton btnElegir = new JButton("Seleccionar");
        btnElegir.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnElegir.setBackground(colorTema);
        btnElegir.setForeground(Color.WHITE);
        btnElegir.setFocusPainted(false);
        btnElegir.setOpaque(true);
        btnElegir.setBorderPainted(false);
        btnElegir.addActionListener(e -> onSeleccionar.run());

        tarjeta.add(btnElegir, BorderLayout.SOUTH);

        return tarjeta;
    }

    private void seleccionarModo(ModoJuegoEnum modo) {
        this.modoSeleccionado = modo;
        try {
            this.estadoSala = conexion.configurarModo(modo);
            dispose();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this,
                    "Error al configurar el modo en el servidor: " + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public ModoJuegoEnum getModoSeleccionado() {
        return modoSeleccionado;
    }

    public SalaEstadoDTO getEstadoSala() {
        return estadoSala;
    }
}
