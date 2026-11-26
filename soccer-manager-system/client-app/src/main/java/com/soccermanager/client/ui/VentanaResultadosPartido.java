package com.soccermanager.client.ui;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soccermanager.client.network.MotorConexion;
import com.soccermanager.common.dto.IncidenciaDTO;
import com.soccermanager.common.dto.ResultadoPartidoDTO;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Ventana de resultados detallados de la jornada.
 * Muestra todos los partidos con sus marcadores, estadísticas e incidencias (goles, tarjetas, etc.).
 */
public class VentanaResultadosPartido extends JDialog {

    private final MotorConexion conexion;
    private final ObjectMapper mapper = new ObjectMapper();
    private List<ResultadoPartidoDTO> partidosCargados = new ArrayList<>();
    private JTable tablaPartidos;
    private DefaultTableModel modeloPartidos;
    private JTable tablaIncidencias;
    private DefaultTableModel modeloIncidencias;
    private JLabel lblPartidoSeleccionado;
    private JButton btnCerrar;

    public VentanaResultadosPartido(Window owner, MotorConexion conexion) {
        super(owner, "Resultados de la Jornada - Detalle de Partidos", ModalityType.APPLICATION_MODAL);
        this.conexion = conexion;
        setSize(900, 600);
        setLocationRelativeTo(owner);
        inicializarComponentes();
        cargarResultados();
    }

    private void inicializarComponentes() {
        JPanel panelPrincipal = new JPanel(new BorderLayout(10, 10));
        panelPrincipal.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JLabel lblTitulo = new JLabel("Resultados de la Jornada - Detalle de Partidos");
        lblTitulo.setFont(new Font("SansSerif", Font.BOLD, 18));
        lblTitulo.setForeground(new Color(0, 102, 204));

        btnCerrar = new JButton("Cerrar");
        btnCerrar.addActionListener(e -> dispose());

        JPanel panelEncabezado = new JPanel(new BorderLayout(10, 0));
        panelEncabezado.add(lblTitulo, BorderLayout.CENTER);
        panelEncabezado.add(btnCerrar, BorderLayout.EAST);
        panelPrincipal.add(panelEncabezado, BorderLayout.NORTH);

        // Panel superior: lista de partidos
        JPanel panelPartidos = new JPanel(new BorderLayout());
        panelPartidos.setBorder(BorderFactory.createTitledBorder("Partidos de la Jornada"));

        String[] columnasPartidos = {"Local", "Goles", "Visitante", "Posesión", "Tiros", "Tiros a puerta", "Faltas"};
        modeloPartidos = new DefaultTableModel(columnasPartidos, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaPartidos = new JTable(modeloPartidos);
        tablaPartidos.setRowHeight(24);
        UiUtils.estilizarCabecera(tablaPartidos);
        tablaPartidos.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int fila = tablaPartidos.getSelectedRow();
                if (fila >= 0) {
                    mostrarIncidencias(fila);
                }
            }
        });

        panelPartidos.add(new JScrollPane(tablaPartidos), BorderLayout.CENTER);

        // Panel inferior: incidencias del partido seleccionado
        JPanel panelInferior = new JPanel(new BorderLayout());
        panelInferior.setBorder(BorderFactory.createTitledBorder("Incidencias del Partido"));

        lblPartidoSeleccionado = new JLabel("Seleccione un partido para ver las incidencias");
        lblPartidoSeleccionado.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblPartidoSeleccionado.setForeground(new Color(0, 102, 204));
        panelInferior.add(lblPartidoSeleccionado, BorderLayout.NORTH);

        String[] columnasIncidencias = {"Minuto", "Tipo", "Jugador", "Equipo", "Detalle"};
        modeloIncidencias = new DefaultTableModel(columnasIncidencias, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaIncidencias = new JTable(modeloIncidencias);
        tablaIncidencias.setRowHeight(22);
        UiUtils.estilizarCabecera(tablaIncidencias);
        panelInferior.add(new JScrollPane(tablaIncidencias), BorderLayout.CENTER);
        panelInferior.setPreferredSize(new Dimension(860, 200));

        JSplitPane detalle = new JSplitPane(JSplitPane.VERTICAL_SPLIT, panelPartidos, panelInferior);
        detalle.setResizeWeight(0.55);
        detalle.setDividerLocation(280);
        panelPrincipal.add(detalle, BorderLayout.CENTER);

        setContentPane(panelPrincipal);
    }

    private void cargarResultados() {
        SwingWorker<List<ResultadoPartidoDTO>, Exception> worker = new SwingWorker<>() {
            @Override
            protected List<ResultadoPartidoDTO> doInBackground() throws Exception {
                return leerPartidos(conexion.obtenerTablaYResultados());
            }

            @Override
            protected void done() {
                try {
                    List<ResultadoPartidoDTO> partidos = get();
                    partidosCargados = partidos;
                    modeloPartidos.setRowCount(0);
                    for (ResultadoPartidoDTO p : partidos) {
                        Object[] fila = {
                                p.getNombreLocal(),
                                p.getGolesLocal() + " - " + p.getGolesVisitante(),
                                p.getNombreVisitante(),
                                p.getPosesionLocal() + "% - " + p.getPosesionVisitante() + "%",
                                p.getTirosLocal() + " - " + p.getTirosVisitante(),
                                p.getTirosAPuertaLocal() + " - " + p.getTirosAPuertaVisitante(),
                                p.getFaltasLocal() + " - " + p.getFaltasVisitante()
                        };
                        modeloPartidos.addRow(fila);
                    }
                    lblPartidoSeleccionado.setText(modeloPartidos.getRowCount() > 0
                            ? "Seleccione un partido para ver las incidencias"
                            : "No hay partidos disponibles");

                    if (!partidos.isEmpty()) {
                        tablaPartidos.setRowSelectionInterval(0, 0);
                        mostrarIncidencias(0);
                    }
                } catch (Exception ex) {
                    lblPartidoSeleccionado.setText("Error al cargar resultados: " + ex.getMessage());
                    lblPartidoSeleccionado.setForeground(Color.RED);
                }
            }
        };
        worker.execute();
    }

    private void mostrarIncidencias(int filaPartido) {
        String nombreLocal = (String) modeloPartidos.getValueAt(filaPartido, 0);
        String nombreVisitante = (String) modeloPartidos.getValueAt(filaPartido, 2);

        SwingWorker<List<IncidenciaDTO>, Exception> worker = new SwingWorker<>() {
            @Override
            protected List<IncidenciaDTO> doInBackground() {
                for (ResultadoPartidoDTO p : partidosCargados) {
                    if (nombreLocal.equals(p.getNombreLocal()) && nombreVisitante.equals(p.getNombreVisitante())) {
                        return p.getIncidencias() != null ? p.getIncidencias() : new ArrayList<>();
                    }
                }
                return new ArrayList<>();
            }

            @Override
            protected void done() {
                try {
                    List<IncidenciaDTO> incidencias = get();
                    modeloIncidencias.setRowCount(0);
                    lblPartidoSeleccionado.setText(
                            "Incidencias de: " + nombreLocal + " vs " + nombreVisitante
                    );

                    if (incidencias != null && !incidencias.isEmpty()) {
                        for (IncidenciaDTO inc : incidencias) {
                            Object[] fila = {
                                    inc.getMinuto(),
                                    inc.getTipo() != null ? inc.getTipo().getEtiqueta() : "-",
                                    inc.getNombreJugador(),
                                    inc.getNombreClub(),
                                    inc.getDescripcion()
                            };
                            modeloIncidencias.addRow(fila);
                        }
                    } else {
                        modeloIncidencias.addRow(new Object[]{"-", "-", "-", "-", "Sin incidencias registradas"});
                    }
                } catch (Exception ex) {
                    lblPartidoSeleccionado.setText("Error al cargar incidencias: " + ex.getMessage());
                    lblPartidoSeleccionado.setForeground(Color.RED);
                }
            }
        };
        worker.execute();
    }

    private List<ResultadoPartidoDTO> leerPartidos(Map<String, Object> data) {
        List<ResultadoPartidoDTO> partidos = mapper.convertValue(
                data.get("resultadosUltimaFecha"),
                new TypeReference<List<ResultadoPartidoDTO>>() {}
        );
        return partidos != null ? partidos : new ArrayList<>();
    }
}