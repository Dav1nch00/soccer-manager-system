package com.soccermanager.client.ui;

import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;

/**
 * Utilidades visuales compartidas por los paneles Swing del cliente.
 */
public final class UiUtils {

    private static final Color AZUL_CABECERA = new Color(0, 102, 204);

    private UiUtils() {
    }

    /**
     * Fuerza un renderer propio para las cabeceras de tabla. Los LookAndFeel
     * de Windows/Nimbus ignoran setForeground() del JTableHeader y pintan el
     * texto blanco sobre un fondo claro; usar un renderer opaco evita que los
     * títulos de las columnas queden invisibles.
     */
    public static void estilizarCabecera(JTable tabla) {
        JTableHeader cabecera = tabla.getTableHeader();

        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                                                           boolean isSelected, boolean hasFocus,
                                                           int row, int column) {
                Component c = super.getTableCellRendererComponent(
                        table, value, isSelected, hasFocus, row, column);
                setBackground(AZUL_CABECERA);
                setForeground(Color.WHITE);
                setFont(new Font("SansSerif", Font.BOLD, 12));
                setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
                setOpaque(true);
                return this;
            }
        };

        cabecera.setDefaultRenderer(renderer);
        cabecera.setBackground(AZUL_CABECERA);
        cabecera.setForeground(Color.WHITE);
        cabecera.setFont(new Font("SansSerif", Font.BOLD, 12));
        cabecera.setReorderingAllowed(false);
        cabecera.repaint();
    }
}
