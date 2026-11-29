package com.shelter.persistence;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Punto ÚNICO de conexión con MySQL (JDBC puro con el driver com.mysql.cj.jdbc.Driver).
 *
 * Configuración: si existe el archivo {@code db.properties} en la carpeta desde la que se ejecuta el
 * programa, se usan sus valores; si no, los valores por defecto de las constantes de abajo.
 * Ver {@code db.properties.ejemplo}.
 *
 * Cada operación pide una conexión nueva con {@link #obtener()} y la cierra con try-with-resources;
 * así nunca quedan conexiones colgadas aunque ocurra un error.
 */
public final class Conexion {

    // ------------------------------------------------------------------
    // Valores por defecto (se pueden cambiar aquí o, mejor, en db.properties)
    // ------------------------------------------------------------------
    public static final String DRIVER = "com.mysql.cj.jdbc.Driver";
    public static final String URL_POR_DEFECTO = "jdbc:mysql://localhost:3306/shelter4casualties";
    public static final String USUARIO_POR_DEFECTO = "root";
    public static final String CLAVE_POR_DEFECTO = "";
    /** Archivo de configuración opcional, buscado en la carpeta de ejecución. */
    public static final String ARCHIVO_CONFIGURACION = "db.properties";
    /**
     * Parámetros de la URL: sin SSL en local, zona horaria de Lima, UTF-8 y un tiempo máximo de
     * 5 s para conectar (si MySQL está apagado, el error aparece rápido en vez de congelar la ventana).
     */
    private static final String PARAMETROS = "useSSL=false&allowPublicKeyRetrieval=true"
            + "&serverTimezone=America/Lima&characterEncoding=UTF-8&connectTimeout=5000";

    private static String url;
    private static String usuario;
    private static String clave;
    private static boolean driverCargado;

    private Conexion() {
        // Clase de utilidad: no se instancia.
    }

    /**
     * Abre una conexión nueva. Quien la pide debe cerrarla (try-with-resources).
     *
     * @throws SQLException          si MySQL no responde, las credenciales son incorrectas, etc.
     * @throws PersistenciaException si el driver mysql-connector-j no está en el classpath
     */
    public static Connection obtener() throws SQLException {
        cargarDriver();
        cargarConfiguracion();
        return DriverManager.getConnection(urlCompleta(), usuario, clave);
    }

    /** URL a la que se conecta el sistema (sin contraseña): se muestra en la interfaz. */
    public static String descripcion() {
        cargarConfiguracion();
        return url + " (usuario " + usuario + ")";
    }

    private static synchronized void cargarDriver() {
        if (driverCargado) {
            return;
        }
        try {
            Class.forName(DRIVER);
            driverCargado = true;
        } catch (ClassNotFoundException e) {
            throw new PersistenciaException("No se encontró el driver de MySQL (" + DRIVER + ").\n"
                    + "Agrega lib/mysql-connector-j-9.1.0.jar al classpath del proyecto "
                    + "(ver GUIA_PROYECTO.md, sección de instalación).", e);
        }
    }

    private static synchronized void cargarConfiguracion() {
        if (url != null) {
            return;
        }
        Properties p = new Properties();
        Path archivo = Path.of(ARCHIVO_CONFIGURACION);
        if (Files.exists(archivo)) {
            try (InputStream entrada = Files.newInputStream(archivo)) {
                p.load(entrada);
            } catch (IOException e) {
                throw new PersistenciaException("No se pudo leer " + archivo.toAbsolutePath() + ": " + e.getMessage(), e);
            }
        }
        url = p.getProperty("db.url", URL_POR_DEFECTO).trim();
        usuario = p.getProperty("db.usuario", USUARIO_POR_DEFECTO).trim();
        clave = p.getProperty("db.clave", CLAVE_POR_DEFECTO);
    }

    private static String urlCompleta() {
        return url + (url.contains("?") ? "&" : "?") + PARAMETROS;
    }

    /**
     * Traduce un SQLException a un mensaje claro para el encargado, indicando qué hacer.
     *
     * @param accion lo que se intentaba hacer, por ejemplo "registrar el ingreso"
     */
    public static PersistenciaException traducir(SQLException e, String accion) {
        String estado = e.getSQLState() == null ? "" : e.getSQLState();
        int codigo = e.getErrorCode();
        String mensaje;
        if (estado.startsWith("08")) {
            mensaje = "No se pudo conectar con MySQL (" + url + ").\n"
                    + "Verifica que el servicio MySQL esté iniciado y que la dirección y el puerto sean correctos.";
        } else if (codigo == 1045) {
            mensaje = "MySQL rechazó el usuario o la contraseña.\nRevisa db.usuario y db.clave en " + ARCHIVO_CONFIGURACION + ".";
        } else if (codigo == 1049) {
            mensaje = "La base de datos no existe.\nEjecuta el script database.sql en MySQL Workbench.";
        } else if (codigo == 1146 || codigo == 1305) {
            mensaje = "Faltan tablas o procedimientos en la base de datos.\nVuelve a ejecutar el script database.sql.";
        } else if (codigo == 1062) {
            mensaje = "Ya existe un registro con esos datos (ID o DNI repetido).";
        } else if (codigo == 1451 || codigo == 1452) {
            mensaje = "La operación rompe una relación entre tablas (llave foránea).";
        } else if (codigo == 3819) {
            mensaje = "Un dato no cumple las reglas de la base de datos: " + e.getMessage();
        } else if ("45000".equals(estado)) {
            mensaje = e.getMessage(); // mensaje propio lanzado con SIGNAL en un procedimiento almacenado
        } else {
            mensaje = "Error de MySQL (código " + codigo + "): " + e.getMessage();
        }
        return new PersistenciaException("Error al " + accion + ".\n" + mensaje, e);
    }
}
