package com.shelter.ui.vistas;

import com.shelter.controller.ShelterController;
import com.shelter.model.RegistroAsignacion;
import com.shelter.model.TipoRecurso;
import com.shelter.persistence.AlbergueDAO;
import com.shelter.ui.componentes.BotonModerno;
import com.shelter.ui.componentes.Formatos;
import com.shelter.ui.componentes.Formularios;
import com.shelter.ui.componentes.Iconos;
import com.shelter.ui.componentes.Renderizadores;
import com.shelter.ui.componentes.Tarjeta;
import com.shelter.ui.tema.Tema;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Historial de entregas (constancias con marca de tiempo, RNF-06) y estado de la base de datos MySQL:
 * conexión actual, recarga y reporte por albergue calculado con procedimientos almacenados.
 */
public class PanelHistorial extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final transient ShelterController controller;
    private final ModeloHistorial modelo = new ModeloHistorial();
    private final JTextField txtBuscar = Formularios.campo("");
    private final JLabel lblTotal = Formularios.etiqueta(" ");
    private final JLabel lblConexion = Formularios.etiqueta(" ");

    public PanelHistorial(ShelterController controller) {
        super(new BorderLayout(0, 14));
        this.controller = controller;
        setOpaque(false);

        JTable tabla = Renderizadores.tabla(modelo,
                () -> controller.historial().isEmpty()
                        ? "Todavía no hay entregas. Ejecuta un reparto en la sección Recursos."
                        : "Ninguna entrega coincide con la búsqueda.");
        Tema.estilizar(tabla);
        tabla.setAutoCreateRowSorter(true);
        tabla.setDefaultRenderer(Object.class, new Renderizadores.Texto());
        tabla.getColumnModel().getColumn(2).setCellRenderer(new Renderizadores.Texto(true));

        txtBuscar.setColumns(22);
        txtBuscar.setToolTipText("Filtra por albergue, código, DNI, nombre o recurso");
        txtBuscar.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refrescar(); }
            @Override public void removeUpdate(DocumentEvent e) { refrescar(); }
            @Override public void changedUpdate(DocumentEvent e) { refrescar(); }
        });
        JPanel buscar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buscar.setOpaque(false);
        buscar.add(lblTotal);
        buscar.add(new JLabel(Iconos.de(Iconos.Figura.LUPA, 16, Tema.TEXTO_SUAVE)));
        buscar.add(txtBuscar);

        Tarjeta tarjetaTabla = new Tarjeta("Historial de entregas de recursos");
        tarjetaTabla.accionesTitulo(buscar);
        tarjetaTabla.contenido(Tema.scroll(tabla));

        // Base de datos: ya no hay "guardar" ni "cargar archivo": cada cambio se guarda al instante en MySQL
        lblConexion.setText("<html>Conectado a <b>" + Renderizadores.escapar(controller.descripcionBaseDeDatos())
                + "</b>. Cada cambio se guarda al instante.</html>");
        BotonModerno btnRecargar = new BotonModerno("Recargar desde MySQL", BotonModerno.Estilo.SECUNDARIO);
        btnRecargar.setIcon(Iconos.de(Iconos.Figura.ABRIR, 16, Tema.TEXTO));
        btnRecargar.setToolTipText("Vuelve a leer todas las tablas (útil si otra persona modificó la base)");
        btnRecargar.addActionListener(e -> {
            controller.recargar();
            Formularios.info(this, "Datos recargados", controller.getAlbergues().size() + " albergue(s) y "
                    + controller.historial().size() + " entrega(s) leídos de MySQL.");
        });
        BotonModerno btnReporte = new BotonModerno("Reporte por albergue", BotonModerno.Estilo.PRIMARIO);
        btnReporte.setIcon(Iconos.de(Iconos.Figura.TABLERO, 16, Tema.TINTA_ACCION));
        btnReporte.setToolTipText("Calculado por los procedimientos almacenados sp_reporte_albergue y sp_stock_vigente");
        btnReporte.addActionListener(e -> mostrarReporte());

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        botones.setOpaque(false);
        botones.add(btnReporte);
        botones.add(btnRecargar);
        botones.add(lblConexion);

        add(tarjetaTabla, BorderLayout.CENTER);
        add(new Tarjeta("Base de datos MySQL").contenido(botones), BorderLayout.SOUTH);
    }

    /**
     * Reporte por albergue calculado DENTRO de MySQL: personas, entregas y total entregado salen de
     * sp_reporte_albergue y el agua vigente de sp_stock_vigente (procedimientos con parámetros OUT).
     */
    private void mostrarReporte() {
        String[] columnas = {"Albergue", "Personas", "Capacidad", "Entregas", "Total entregado", "Agua vigente"};
        List<Object[]> filas = new ArrayList<>();
        for (com.shelter.model.Albergue a : controller.getAlbergues()) {
            AlbergueDAO.ReporteAlbergue r = controller.reporteAlbergue(a.getId());
            double agua = controller.stockVigente(a.getId(), TipoRecurso.AGUA);
            filas.add(new Object[]{a.getId() + " · " + a.getNombre(), r.ocupados(), r.capacidad(), r.entregas(),
                    Formatos.numero(r.totalEntregado()), Formatos.cantidad(agua, "litros")});
        }
        JTable tabla = new JTable(new javax.swing.table.DefaultTableModel(filas.toArray(new Object[0][]), columnas) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int fila, int columna) {
                return false;
            }
        });
        Tema.estilizar(tabla);
        tabla.setDefaultRenderer(Object.class, new Renderizadores.Texto());
        javax.swing.JScrollPane sp = Tema.scroll(tabla);
        sp.setPreferredSize(new java.awt.Dimension(760, Math.min(420, 60 + filas.size() * 40)));
        JPanel contenido = new JPanel(new BorderLayout(0, 10));
        contenido.add(Formularios.nota("Datos calculados por MySQL con los procedimientos almacenados "
                + "sp_reporte_albergue y sp_stock_vigente (parámetros OUT)."), BorderLayout.NORTH);
        contenido.add(sp, BorderLayout.CENTER);
        javax.swing.JOptionPane.showMessageDialog(this, contenido, "Reporte por albergue",
                javax.swing.JOptionPane.PLAIN_MESSAGE);
    }

    public void refrescar() {
        String filtro = txtBuscar.getText().trim().toLowerCase(Locale.ROOT);
        List<RegistroAsignacion> todos = controller.historial();
        List<RegistroAsignacion> visibles = new ArrayList<>();
        for (RegistroAsignacion r : todos) {
            String texto = String.join(" ", r.getIdAlbergue(), r.getIdDamnificado(), r.getDni(),
                    r.getNombreDamnificado(), r.getRecurso()).toLowerCase(Locale.ROOT);
            if (filtro.isEmpty() || texto.contains(filtro)) {
                visibles.add(r);
            }
        }
        Collections.reverse(visibles); // lo más reciente primero
        modelo.setDatos(visibles);
        lblTotal.setText(visibles.size() + " de " + todos.size() + " entregas");
    }

    private static final class ModeloHistorial extends AbstractTableModel {
        private static final long serialVersionUID = 1L;
        private static final String[] COLUMNAS = {"Fecha y hora", "Albergue", "Código", "DNI", "Damnificado",
                "Recurso", "Cantidad", "Próxima entrega"};
        private transient List<RegistroAsignacion> datos = List.of();

        void setDatos(List<RegistroAsignacion> nuevos) {
            datos = List.copyOf(nuevos);
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return datos.size(); }
        @Override public int getColumnCount() { return COLUMNAS.length; }
        @Override public String getColumnName(int c) { return COLUMNAS[c]; }

        @Override
        public Object getValueAt(int fila, int col) {
            RegistroAsignacion r = datos.get(fila);
            return switch (col) {
                case 0 -> r.getFechaHora().format(FORMATO);
                case 1 -> r.getIdAlbergue();
                case 2 -> r.getIdDamnificado();
                case 3 -> r.getDni();
                case 4 -> r.getNombreDamnificado();
                case 5 -> r.getRecurso();
                case 6 -> com.shelter.ui.componentes.Formatos.cantidad(r.getCantidad(), r.getUnidad());
                default -> r.getProximaEntrega().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            };
        }
    }
}
