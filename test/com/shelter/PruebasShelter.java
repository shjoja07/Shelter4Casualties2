package com.shelter;

import com.shelter.model.Albergue;
import com.shelter.model.Alerta;
import com.shelter.model.Damnificado;
import com.shelter.model.DamnificadoGeneral;
import com.shelter.model.DamnificadoMenor;
import com.shelter.model.DamnificadoVulnerable;
import com.shelter.model.NivelPrioridad;
import com.shelter.model.NivelSemaforo;
import com.shelter.model.Recurso;
import com.shelter.model.RegistroAsignacion;
import com.shelter.model.TipoRecurso;
import com.shelter.service.AlbergueService;
import com.shelter.service.AlbergueService.ResultadoDerivacion;
import com.shelter.service.AlbergueService.ResultadoIngreso;
import com.shelter.service.AsignacionRecurso;
import com.shelter.service.FiltroAlbergue;
import com.shelter.ui.componentes.Formularios;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Pruebas de la lógica de negocio. Corren en cualquier
 * equipo con Java 17 sin descargar librerías. Además, cada prueba es una lambda; en caso salga
 * una excepción o una verificación falla, se cuenta como fallo.
 *
 * Ejecución:  java -cp out com.shelter.PruebasShelter   (el programa termina con código 1 si algo falla)
 */
public class PruebasShelter {

    private static int exitosas = 0;
    private static int fallidas = 0;

    // ---------- mini-marco de pruebas ----------
    private interface Prueba { void ejecutar() throws Exception; }

    private static void prueba(String nombre, Prueba p) {
        try {
            p.ejecutar();
            exitosas++;
            System.out.println("  OK    " + nombre);
        } catch (Throwable t) {
            fallidas++;
            System.out.println("  FALLA " + nombre + "  ->  " + t);
        }
    }

    private static void verificar(boolean condicion, String mensaje) {
        if (!condicion) {
            throw new AssertionError(mensaje);
        }
    }

    private static void esperarExcepcion(Prueba p, String mensaje) {
        try {
            p.ejecutar();
        } catch (IllegalArgumentException e) {
            return;
        } catch (Exception e) {
            throw new AssertionError(mensaje + " (se lanzó otra excepción: " + e + ")");
        }
        throw new AssertionError(mensaje + " (no lanzó IllegalArgumentException)");
    }

    // ---------- datos de ayuda ----------
    private static int contadorDni = 10000000;

    private static String dni() {
        return String.valueOf(contadorDni++);
    }

    private static Damnificado general(int edad) {
        return new DamnificadoGeneral(dni(), "Persona " + contadorDni, edad, false);
    }

    private static AlbergueService servicioConDosAlbergues() {
        AlbergueService s = new AlbergueService();
        s.registrarAlbergue(new Albergue("A1", "Central", "Lima Centro", "Coliseo", 2, 14));
        s.registrarAlbergue(new Albergue("A2", "Norte", "Los Olivos", "Colegio", 5, 40));
        return s;
    }

    private static Recurso agua(double litros) {
        return new Recurso(TipoRecurso.AGUA, "Agua", "litros", litros, null);
    }

    public static void main(String[] args) {
        System.out.println("=== PRUEBAS SHELTER 4 CASUALTIES 2 ===");

        // ------------------------------------------------------------------
        System.out.println("\n[Albergue y validaciones]");
        prueba("la ocupación se deriva de la lista de damnificados", () -> {
            Albergue a = new Albergue("X", "X", "d", 3);
            verificar(a.getOcupacionActual() == 0, "debe iniciar en 0");
            a.alojar(general(30));
            a.alojar(general(31));
            verificar(a.getOcupacionActual() == 2 && a.getCuposDisponibles() == 1, "ocupación 2, cupos 1");
        });
        prueba("cada refugio inicia con todos los tipos de recurso registrados en cero", () -> {
            Albergue a = new Albergue("X", "X", "d", 3);
            verificar(a.getRecursos().size() == TipoRecurso.values().length, "catálogo completo");
            verificar(a.getEstadoSemaforo() == NivelSemaforo.ROJO, "la carencia crítica inicial es ROJA");
            for (TipoRecurso tipo : TipoRecurso.values()) {
                verificar(a.getRecursos().stream().anyMatch(r -> r.getTipo() == tipo
                        && r.getCantidadDisponible() == 0), "falta " + tipo);
            }
        });
        prueba("el calendario de vencimiento permite activar, elegir y borrar una fecha", () -> {
            Formularios.CampoFecha calendario = new Formularios.CampoFecha();
            verificar(calendario.getFecha() == null, "sin marcar, el lote no vence");
            LocalDate vencimiento = LocalDate.of(2027, 6, 15);
            calendario.setFecha(vencimiento);
            verificar(vencimiento.equals(calendario.getFecha()), "conservar fecha seleccionada");
            calendario.setFecha(null);
            verificar(calendario.getFecha() == null, "se puede quitar el vencimiento");
        });
        prueba("no se puede modificar la lista de damnificados desde fuera", () -> {
            Albergue a = new Albergue("X", "X", "d", 3);
            boolean bloqueado = false;
            try {
                a.getDamnificados().add(general(20));
            } catch (UnsupportedOperationException e) {
                bloqueado = true;
            }
            verificar(bloqueado, "la lista debe ser de solo lectura");
        });
        prueba("alojar rechaza al llegar a la capacidad máxima", () -> {
            Albergue a = new Albergue("X", "X", "d", 1);
            verificar(a.alojar(general(20)), "el primero entra");
            verificar(!a.alojar(general(21)), "el segundo no cabe");
        });
        prueba("capacidad <= 0 y datos vacíos lanzan excepción", () -> {
            esperarExcepcion(() -> new Albergue("X", "X", "d", 0), "capacidad 0");
            esperarExcepcion(() -> new Albergue("X", "X", "d", -3), "capacidad negativa");
            esperarExcepcion(() -> new Albergue(" ", "X", "d", 3), "id vacío");
            esperarExcepcion(() -> new Albergue("X", "X", "d", "t", 3, -5), "área negativa");
        });
        prueba("ID de albergue duplicado se rechaza (sin distinguir mayúsculas)", () -> {
            AlbergueService s = servicioConDosAlbergues();
            verificar(!s.registrarAlbergue(new Albergue("a1", "Otro", "d", 5)), "a1 ya existe como A1");
            verificar(s.getAlbergues().size() == 2, "no se agregó");
        });
        prueba("cada ingreso recibe un código alfanumérico del refugio", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Damnificado primero = general(30);
            Damnificado segundo = general(31);
            verificar(s.registrarIngreso("A1", primero) == ResultadoIngreso.INGRESADO, "primer ingreso");
            verificar(s.registrarIngreso("A1", segundo) == ResultadoIngreso.INGRESADO, "segundo ingreso");
            verificar(primero.getId().matches("CENTR-\\d{5}"), "prefijo del refugio: " + primero.getId());
            verificar(segundo.getId().matches("CENTR-\\d{5}"), "prefijo del refugio: " + segundo.getId());
            verificar(!primero.getId().equals(segundo.getId()), "códigos distintos");
        });
        prueba("edad inválida y menor de 18 estricto", () -> {
            esperarExcepcion(() -> new DamnificadoGeneral(dni(), "X", -1, false), "edad negativa");
            esperarExcepcion(() -> new DamnificadoGeneral(dni(), "X", 200, false), "edad > 120");
            esperarExcepcion(() -> new DamnificadoMenor(dni(), "X", 18, false, null), "un menor debe tener < 18");
            esperarExcepcion(() -> new DamnificadoGeneral(" ", "X", 30, false), "DNI vacío");
        });
        prueba("validación de formato de DNI", () -> {
            verificar(Damnificado.esDniValido("12345678"), "8 dígitos es válido");
            verificar(!Damnificado.esDniValido("1234567"), "7 dígitos no");
            verificar(!Damnificado.esDniValido("1234567a"), "letras no");
            verificar(!Damnificado.esDniValido(null), "null no");
        });

        // ------------------------------------------------------------------
        System.out.println("\n[Prioridad unificada]");
        prueba("general adulto = BAJA; adulto mayor y niño de 5 años = ALTA", () -> {
            verificar(general(30).getNivelPrioridad() == NivelPrioridad.BAJA, "30 años BAJA");
            verificar(general(60).getNivelPrioridad() == NivelPrioridad.ALTA, "60 años ALTA");
            verificar(general(5).getNivelPrioridad() == NivelPrioridad.ALTA, "5 años ALTA");
            verificar(general(6).getNivelPrioridad() == NivelPrioridad.BAJA, "6 años BAJA");
        });
        prueba("atención médica en un General ya cuenta (antes se perdía) = CRITICA", () -> {
            Damnificado d = new DamnificadoGeneral(dni(), "Herido", 30, true);
            verificar(d.getNivelPrioridad() == NivelPrioridad.CRITICA, "debe ser CRITICA");
        });
        prueba("el vulnerable NUNCA es BAJA", () -> {
            Damnificado cronico = new DamnificadoVulnerable(dni(), "C", 30, false, "", false, true);
            Damnificado basico = new DamnificadoVulnerable(dni(), "B", 30, false, "Discapacitado", false, false);
            Damnificado gestante = new DamnificadoVulnerable(dni(), "G", 28, false, "", true, false);
            Damnificado urgente = new DamnificadoVulnerable(dni(), "U", 28, true, "", false, false);
            verificar(cronico.getNivelPrioridad() == NivelPrioridad.MEDIA, "crónico MEDIA");
            verificar(basico.getNivelPrioridad() == NivelPrioridad.MEDIA, "básico MEDIA");
            verificar(gestante.getNivelPrioridad() == NivelPrioridad.ALTA, "gestante ALTA");
            verificar(urgente.getNivelPrioridad() == NivelPrioridad.CRITICA, "atención médica CRITICA");
        });
        prueba("el número de prioridad y el texto no se contradicen", () -> {
            Damnificado gestante = new DamnificadoVulnerable(dni(), "G", 28, false, "", true, false);
            verificar(gestante.determinarNivelPrioridad().startsWith("ALTA"), "texto ALTA");
            verificar(new AlbergueService().calcularPrioridadAsignacion(gestante) == NivelPrioridad.ALTA.getOrden(),
                    "número consistente con el nivel");
        });
        prueba("menor sin tutor sube a ALTA; menor acompañado de 10 años es BAJA", () -> {
            Damnificado solo = new DamnificadoMenor(dni(), "Solo", 10, false, null);
            Damnificado acompanado = new DamnificadoMenor(dni(), "Acomp", 10, false, "11111111", "Madre", "madre");
            verificar(solo.getNivelPrioridad() == NivelPrioridad.ALTA, "no acompañado ALTA");
            verificar(acompanado.getNivelPrioridad() == NivelPrioridad.BAJA, "acompañado BAJA");
        });
        prueba("el constructor del menor guarda nombre del tutor y parentesco (bug corregido)", () -> {
            DamnificadoMenor m = new DamnificadoMenor(dni(), "Niña", 9, false, "22222222", "Rosa Pérez", "tía");
            verificar("Rosa Pérez".equals(m.getNombreTutor()), "nombre del tutor");
            verificar("tía".equals(m.getParentesco()), "parentesco");
            verificar(m.tieneTutor(), "tiene tutor");
        });

        // ------------------------------------------------------------------
        System.out.println("\n[Ingreso, derivación y salida (RF-02, RF-08)]");
        prueba("registrarIngreso distingue cada resultado", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Damnificado d1 = general(30);
            verificar(s.registrarIngreso("A1", d1) == ResultadoIngreso.INGRESADO, "ingresa");
            verificar(s.registrarIngreso("ZZ", general(30)) == ResultadoIngreso.ALBERGUE_NO_ENCONTRADO, "no existe");
            verificar(s.registrarIngreso("A2", d1) == ResultadoIngreso.IDENTIDAD_DUPLICADA, "misma identidad en otro albergue");
            s.registrarIngreso("A1", general(31));
            verificar(s.registrarIngreso("A1", general(32)) == ResultadoIngreso.SIN_CUPO, "A1 (cap. 2) lleno");
        });
        prueba("derivar MUEVE a la persona: origen -1, destino +1 y listas correctas", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Damnificado d = general(40);
            s.registrarIngreso("A1", d);
            String idOrigen = d.getId();
            verificar(s.derivarDamnificado("A1", "A2", idOrigen) == ResultadoDerivacion.DERIVADO, "derivado");
            Albergue a1 = s.buscarPorId("A1").get();
            Albergue a2 = s.buscarPorId("A2").get();
            verificar(a1.getOcupacionActual() == 0, "origen quedó en 0");
            verificar(a2.getOcupacionActual() == 1, "destino quedó en 1");
            verificar(a1.buscarDamnificado(d.getDni()).isEmpty(), "ya no está en el origen");
            verificar(a2.buscarDamnificado(d.getDni()).isPresent(), "ya está en el destino");
        });
        prueba("derivar: casos de error no cambian nada", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Damnificado d = general(40);
            s.registrarIngreso("A1", d);
            String id = d.getId();
            verificar(s.derivarDamnificado("A1", "A1", id) == ResultadoDerivacion.MISMO_ALBERGUE, "mismo albergue");
            verificar(s.derivarDamnificado("A1", "ZZ", id) == ResultadoDerivacion.DESTINO_NO_ENCONTRADO, "destino");
            verificar(s.derivarDamnificado("ZZ", "A2", id) == ResultadoDerivacion.ORIGEN_NO_ENCONTRADO, "origen");
            verificar(s.derivarDamnificado("A1", "A2", "99999999") == ResultadoDerivacion.DAMNIFICADO_NO_ENCONTRADO, "persona");
            verificar(s.buscarPorId("A1").get().getOcupacionActual() == 1, "A1 sigue con 1");
        });
        prueba("derivar a un albergue lleno no mueve a nadie", () -> {
            AlbergueService s = new AlbergueService();
            s.registrarAlbergue(new Albergue("A", "A", "d", 1));
            s.registrarAlbergue(new Albergue("B", "B", "d", 1));
            Damnificado x = general(30);
            Damnificado y = general(31);
            s.registrarIngreso("A", x);
            s.registrarIngreso("B", y);
            verificar(s.derivarDamnificado("A", "B", x.getId()) == ResultadoDerivacion.DESTINO_SIN_CUPO, "sin cupo");
            verificar(s.buscarPorId("A").get().buscarDamnificado(x.getDni()).isPresent(), "x sigue en A");
        });
        prueba("registrarSalida libera el cupo", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Damnificado d = general(40);
            s.registrarIngreso("A1", d);
            verificar(s.registrarSalida("A1", d.getId()), "sale");
            verificar(s.buscarPorId("A1").get().getOcupacionActual() == 0, "cupo liberado");
            verificar(!s.registrarSalida("A1", d.getId()), "no puede salir dos veces");
        });

        // ------------------------------------------------------------------
        System.out.println("\n[Reparto de recursos (RF-04)]");
        prueba("stock fraccionario: no lanza excepción y no deja negativos (bug crítico corregido)", () -> {
            AlbergueService s = servicioConDosAlbergues();
            s.registrarIngreso("A2", general(30));
            s.registrarIngreso("A2", general(31));
            s.registrarIngreso("A2", general(32));
            Albergue a2 = s.buscarPorId("A2").get();
            Recurso arroz = new Recurso(TipoRecurso.ALIMENTO, "Arroz", "kg", 2.5, null);
            s.registrarRecurso("A2", arroz);
            AsignacionRecurso asig = new AsignacionRecurso(s);
            List<RegistroAsignacion> r = asig.asignar(a2, arroz, 10);
            double entregado = r.stream().mapToDouble(RegistroAsignacion::getCantidad).sum();
            verificar(Math.abs(entregado - 2.0) < 1e-9, "solo se entregan raciones completas: " + entregado);
            verificar(Math.abs(arroz.getCantidadDisponible() - 0.5) < 1e-9,
                    "el sobrante no se reparte como ración parcial");
        });
        prueba("con poco stock, recibe primero quien tiene mayor prioridad", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Damnificado comun = general(30);
            Damnificado critico = new DamnificadoGeneral(dni(), "Herido", 30, true);
            Damnificado mayor = general(70);
            s.registrarIngreso("A2", comun);
            s.registrarIngreso("A2", mayor);
            s.registrarIngreso("A2", critico);
            Albergue a2 = s.buscarPorId("A2").get();
            Recurso pan = new Recurso(TipoRecurso.ALIMENTO, "Pan", "kg", 2, null);
            s.registrarRecurso("A2", pan);
            List<RegistroAsignacion> r = new AsignacionRecurso(s).asignar(a2, pan, 5);
            verificar(r.size() == 2, "solo alcanza para 2");
            verificar(r.get(0).getDni().equals(critico.getDni()), "primero el crítico");
            verificar(r.get(1).getDni().equals(mayor.getDni()), "segundo el adulto mayor");
        });
        prueba("desempate por tiempo: en la 2.ª ronda recibe quien no recibió antes", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Damnificado p1 = general(30);
            Damnificado p2 = general(31);
            s.registrarIngreso("A2", p1);
            s.registrarIngreso("A2", p2);
            Albergue a2 = s.buscarPorId("A2").get();
            Recurso pan = new Recurso(TipoRecurso.ALIMENTO, "Pan", "kg", 10, null);
            s.registrarRecurso("A2", pan);
            AsignacionRecurso asig = new AsignacionRecurso(s);
            asig.asignar(a2, pan, 1);                       // 1.ª ronda: solo uno recibe
            String recibio = asig.getHistorial().get(0).getDni();
            List<RegistroAsignacion> segunda = asig.asignar(a2, pan, 1); // 2.ª ronda
            verificar(!segunda.get(0).getDni().equals(recibio), "debe recibir el otro (no repetir al mismo)");
        });
        prueba("cada entrega registra su cobertura y vuelve a estar pendiente al vencer", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Damnificado persona = general(30);
            s.registrarIngreso("A2", persona);
            Albergue a2 = s.buscarPorId("A2").get();
            Recurso pan = new Recurso(TipoRecurso.ALIMENTO, "Pan", "kg", 10, null);
            s.registrarRecurso("A2", pan);
            AsignacionRecurso asig = new AsignacionRecurso(s);
            LocalDate hoy = LocalDate.now();
            RegistroAsignacion entrega = asig.asignar(a2, pan, 2, 2, 3).get(0);
            verificar(entrega.getDiasCobertura() == 3, "la constancia guarda el plazo");
            verificar(entrega.getProximaEntrega().equals(hoy.plusDays(3)), "fecha de próxima entrega");
            verificar(asig.pendientesPorRepartir(a2, pan, hoy).isEmpty(), "cubierto hoy");
            verificar(asig.pendientesPorRepartir(a2, pan, hoy.plusDays(2)).isEmpty(), "aún cubierto");
            verificar(asig.pendientesPorRepartir(a2, pan, hoy.plusDays(3)).size() == 1, "pendiente al vencer");
            verificar(asig.previsualizar(a2, pan, 2, 2, 1).isEmpty(),
                    "no se repite la entrega mientras sigue cubierta");
        });
        prueba("el último damnificado queda pendiente si solo alcanza para una ración parcial", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Damnificado p1 = general(30);
            Damnificado p2 = general(31);
            s.registrarIngreso("A2", p1);
            s.registrarIngreso("A2", p2);
            Albergue a2 = s.buscarPorId("A2").get();
            Recurso pan = new Recurso(TipoRecurso.ALIMENTO, "Pan", "kg", 1.5, null);
            s.registrarRecurso("A2", pan);
            AsignacionRecurso asig = new AsignacionRecurso(s);
            List<Damnificado> orden = asig.calcularOrdenPrioridad(a2, pan);
            List<RegistroAsignacion> entregas = asig.asignar(a2, pan, 1.5, 1, 4);
            verificar(entregas.size() == 1 && entregas.get(0).getIdDamnificado().equals(orden.get(0).getId()),
                    "solo la primera persona recibe la ración completa");
            List<Damnificado> pendientes = asig.pendientesPorRepartir(a2, pan, LocalDate.now());
            verificar(pendientes.size() == 1 && pendientes.get(0).getId().equals(orden.get(1).getId()),
                    "la persona sin ración completa sigue pendiente");
            verificar(Math.abs(pan.getCantidadDisponible() - 0.5) < 1e-9, "queda 0.5 sin distribuir");
        });
        prueba("el tablero puede detectar cuándo una ronda vencida necesita reposición", () -> {
            AlbergueService s = servicioConDosAlbergues();
            s.registrarIngreso("A2", general(30));
            s.registrarIngreso("A2", general(31));
            Albergue a2 = s.buscarPorId("A2").get();
            Recurso pan = new Recurso(TipoRecurso.ALIMENTO, "Pan", "unidades", 2, null);
            s.registrarRecurso("A2", pan);
            AsignacionRecurso asig = new AsignacionRecurso(s);
            asig.asignar(a2, pan, 1, 1, 1);

            var hoy = asig.resumenRepartosPendientes(a2, LocalDate.now()).stream()
                    .filter(r -> r.recurso().getNombre().equals("Pan")).findFirst().orElseThrow();
            verificar(hoy.personasPendientes() == 1 && hoy.cantidadFaltante() == 0,
                    "la ronda de hoy todavía tiene stock suficiente");
            var manana = asig.resumenRepartosPendientes(a2, LocalDate.now().plusDays(1)).stream()
                    .filter(r -> r.recurso().getNombre().equals("Pan")).findFirst().orElseThrow();
            verificar(manana.personasPendientes() == 2, "ambas personas requieren una nueva ronda mañana");
            verificar(manana.cantidadRequerida() == 2 && manana.stockDisponible() == 1
                    && manana.cantidadFaltante() == 1, "el aviso informa el déficit exacto");
        });
        prueba("la MEDICINA solo se reparte a quien la necesita", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Damnificado sano = general(30);
            Damnificado cronico = new DamnificadoVulnerable(dni(), "Crónico", 50, false, "", false, true);
            s.registrarIngreso("A2", sano);
            s.registrarIngreso("A2", cronico);
            Albergue a2 = s.buscarPorId("A2").get();
            Recurso med = new Recurso(TipoRecurso.MEDICINA, "Insulina", "dosis", 10, null);
            s.registrarRecurso("A2", med);
            List<RegistroAsignacion> r = new AsignacionRecurso(s).asignar(a2, med, 10);
            verificar(r.size() == 1 && r.get(0).getDni().equals(cronico.getDni()), "solo el crónico recibe");
        });
        prueba("el agua usa 15 L por persona por defecto (mínimo Sphere)", () -> {
            AlbergueService s = servicioConDosAlbergues();
            s.registrarIngreso("A2", general(30));
            Albergue a2 = s.buscarPorId("A2").get();
            Recurso agua = agua(100);
            s.registrarRecurso("A2", agua);
            List<RegistroAsignacion> r = new AsignacionRecurso(s).asignar(a2, agua, 100);
            verificar(r.size() == 1 && Math.abs(r.get(0).getCantidad() - 15.0) < 1e-9, "15 L a la persona");
        });
        prueba("validaciones del reparto: vencido, ajeno y cantidades inválidas", () -> {
            AlbergueService s = servicioConDosAlbergues();
            s.registrarIngreso("A2", general(30));
            Albergue a2 = s.buscarPorId("A2").get();
            AsignacionRecurso asig = new AsignacionRecurso(s);
            Recurso vencido = new Recurso(TipoRecurso.ALIMENTO, "Lata", "u", 5, LocalDate.now().minusDays(1));
            a2.registrarRecurso(vencido); // se agrega directo al modelo para simular un lote que venció
            esperarExcepcion(() -> asig.asignar(a2, vencido, 1), "recurso vencido");
            Recurso ajeno = new Recurso(TipoRecurso.ALIMENTO, "Ajeno", "u", 5, null);
            esperarExcepcion(() -> asig.asignar(a2, ajeno, 1), "recurso que no es del albergue");
            Recurso ok = new Recurso(TipoRecurso.ALIMENTO, "Ok", "u", 5, null);
            a2.registrarRecurso(ok);
            esperarExcepcion(() -> asig.asignar(a2, ok, 0), "cantidad 0");
            esperarExcepcion(() -> asig.asignar(a2, ok, Double.NaN), "NaN");
            esperarExcepcion(() -> asig.asignar(a2, ok, 5, -1), "por persona negativa");
            esperarExcepcion(() -> asig.asignar(a2, ok, 5, 1, 0), "cobertura cero");
        });
        prueba("registrarRecurso: suma lotes iguales, rechaza vencidos y agua que no esté en litros", () -> {
            AlbergueService s = servicioConDosAlbergues();
            s.registrarRecurso("A1", new Recurso(TipoRecurso.ALIMENTO, "Arroz", "kg", 5, null));
            s.registrarRecurso("A1", new Recurso(TipoRecurso.ALIMENTO, "arroz", "KG", 3, null));
            List<Recurso> arroz = s.buscarPorId("A1").get().getRecursos().stream()
                    .filter(r -> r.getTipo() == TipoRecurso.ALIMENTO && r.getNombre().equals("Arroz")).toList();
            verificar(arroz.size() == 1, "un solo lote idéntico");
            verificar(Math.abs(arroz.get(0).getCantidadDisponible() - 8) < 1e-9, "suma 8");
            esperarExcepcion(() -> s.registrarRecurso("A1",
                    new Recurso(TipoRecurso.ALIMENTO, "Viejo", "kg", 1, LocalDate.now().minusDays(2))), "vencido");
            esperarExcepcion(() -> s.registrarRecurso("A1",
                    new Recurso(TipoRecurso.AGUA, "Agua", "botellas", 10, null)), "agua en botellas");
            verificar(!s.registrarRecurso("ZZ", agua(10)), "albergue inexistente devuelve false");
        });
        prueba("actualizarRecurso cambia cantidad y fecha del inventario", () -> {
            AlbergueService s = servicioConDosAlbergues();
            Recurso r = new Recurso(TipoRecurso.ALIMENTO, "Arroz", "kg", 5, null);
            s.registrarRecurso("A1", r);
            verificar(s.actualizarRecurso("A1", r, 20, LocalDate.now().plusDays(30)), "actualiza");
            verificar(Math.abs(r.getCantidadDisponible() - 20) < 1e-9, "cantidad 20");
            esperarExcepcion(() -> s.actualizarRecurso("A1", r, -1, null), "cantidad negativa");
        });

        // ------------------------------------------------------------------
        System.out.println("\n[Semáforo y mínimos Sphere (RF-05, RF-06)]");
        prueba("ocupación: con recursos suficientes 70% AMARILLO, 90% o más ROJO", () -> {
            AlbergueService s = new AlbergueService();
            s.registrarAlbergue(new Albergue("O", "O", "d", 10)); // sin área: no se evalúa espacio
            Albergue o = s.buscarPorId("O").get();
            verificar(s.calcularSemaforo(o) == NivelSemaforo.ROJO, "vacío sin recursos críticos = ROJO");
            for (int i = 0; i < 7; i++) {
                s.registrarIngreso("O", general(30));
                if (i < 6) {
                    // mantener agua y alimentos para aislar el efecto de la ocupación
                    s.registrarRecurso("O", new Recurso(TipoRecurso.ALIMENTO, "A" + i, "kg", 1, null));
                }
            }
            s.registrarRecurso("O", agua(1000));
            s.registrarRecurso("O", new Recurso(TipoRecurso.MEDICINA, "M", "u", 5, null));
            verificar(s.buscarPorId("O").get().getEstadoSemaforo() == NivelSemaforo.AMARILLO, "7/10 = 70% AMARILLO");
            for (int i = 0; i < 2; i++) {
                s.registrarIngreso("O", general(30));
            }
            verificar(s.calcularSemaforo(o) == NivelSemaforo.ROJO, "9/10 = 90% ROJO");
        });
        prueba("un refugio vacío con agua registrada en cero queda ROJO", () -> {
            AlbergueService s = new AlbergueService();
            Albergue albergue = new Albergue("A", "A", "d", 5);
            s.registrarAlbergue(albergue);
            verificar(albergue.getCantidadTotal(TipoRecurso.AGUA) == 0, "agua registrada en cero");
            verificar(albergue.getEstadoSemaforo() == NivelSemaforo.ROJO, "sin recursos críticos = ROJO");
        });
        prueba("agua: por debajo de 15 L/persona AMARILLO; por debajo de 7.5 ROJO; suficiente = sin alerta", () -> {
            AlbergueService s = new AlbergueService();
            s.registrarAlbergue(new Albergue("W", "W", "d", 100));
            Albergue w = s.buscarPorId("W").get();
            s.registrarIngreso("W", general(30));
            s.registrarIngreso("W", general(31));
            Recurso a = agua(20);                       // 10 L/persona
            s.registrarRecurso("W", a);
            verificar(tieneAlerta(s.validarMinimosSphere(w), "AGUA", NivelSemaforo.AMARILLO), "10 L/p AMARILLO");
            s.actualizarRecurso("W", a, 10, null);      // 5 L/persona
            verificar(tieneAlerta(s.validarMinimosSphere(w), "AGUA", NivelSemaforo.ROJO), "5 L/p ROJO");
            s.actualizarRecurso("W", a, 40, null);      // 20 L/persona
            verificar(s.validarMinimosSphere(w).stream().noneMatch(x -> x.codigo().equals("AGUA")), "20 L/p sin alerta");
        });
        prueba("la cobertura de agua muestra días calculados con el mínimo diario y la ocupación", () -> {
            AlbergueService s = new AlbergueService();
            verificar(Math.abs(s.diasCoberturaAgua(140, 1) - (140.0 / 15)) < 1e-9,
                    "140 L para una persona equivalen a 9.33 días al mínimo");
            verificar(Math.abs(s.diasCoberturaAgua(140, 2) - (140.0 / 30)) < 1e-9,
                    "140 L para dos personas equivalen a 4.67 días al mínimo");
            verificar(s.diasCoberturaAgua(140, 0) == 0, "sin ocupantes no se calcula consumo");
        });
        prueba("espacio: menos de 3.5 m²/persona = ROJO (hacinamiento)", () -> {
            AlbergueService s = new AlbergueService();
            s.registrarAlbergue(new Albergue("E", "E", "d", "Carpa", 4, 6)); // 6 m²
            s.registrarIngreso("E", general(30));
            s.registrarIngreso("E", general(31)); // 3 m²/persona < 3.5
            verificar(tieneAlerta(s.validarMinimosSphere(s.buscarPorId("E").get()), "ESPACIO", NivelSemaforo.ROJO), "hacinamiento");
        });
        prueba("capacidad declarada mayor a la que permite el área = alerta", () -> {
            AlbergueService s = new AlbergueService();
            Albergue a = new Albergue("C", "C", "d", "Carpa", 10, 14); // 14/3.5 = 4 personas máx.
            s.registrarAlbergue(a);
            verificar(s.capacidadSegunEspacio(a) == 4, "máximo 4 personas");
            verificar(tieneAlerta(s.validarMinimosSphere(a), "CAPACIDAD", NivelSemaforo.AMARILLO), "alerta de capacidad");
        });
        prueba("recurso crítico sin stock con ocupantes = ROJO; lote vencido = AMARILLO", () -> {
            AlbergueService s = new AlbergueService();
            s.registrarAlbergue(new Albergue("R", "R", "d", 100));
            Albergue r = s.buscarPorId("R").get();
            s.registrarIngreso("R", general(30));
            verificar(tieneAlerta(s.evaluarRecursos(r), "RECURSO_FALTANTE", NivelSemaforo.ROJO), "falta ALIMENTO/MEDICINA");
            r.registrarRecurso(new Recurso(TipoRecurso.ABRIGO, "Manta vieja", "u", 3, LocalDate.now().minusDays(1)));
            verificar(tieneAlerta(s.evaluarRecursos(r), "RECURSO_VENCIDO", NivelSemaforo.AMARILLO), "lote vencido");
        });
        prueba("un albergue completo y abastecido queda VERDE", () -> {
            AlbergueService s = new AlbergueService();
            s.registrarAlbergue(new Albergue("V", "V", "d", "Colegio", 10, 100));
            s.registrarIngreso("V", general(30));
            s.registrarRecurso("V", agua(100));
            s.registrarRecurso("V", new Recurso(TipoRecurso.ALIMENTO, "Arroz", "kg", 10, null));
            s.registrarRecurso("V", new Recurso(TipoRecurso.MEDICINA, "Paracetamol", "u", 10, null));
            verificar(s.buscarPorId("V").get().getEstadoSemaforo() == NivelSemaforo.VERDE,
                    "esperado VERDE, alertas: " + s.obtenerAlertas(s.buscarPorId("V").get()));
        });

        // ------------------------------------------------------------------
        System.out.println("\n[Filtros (RF-07) y consultas (RF-09)]");
        prueba("filtrar por cupo, distrito, nivel y recurso faltante", () -> {
            AlbergueService s = servicioConDosAlbergues();
            s.registrarIngreso("A1", general(30));
            s.registrarIngreso("A1", general(31)); // A1 lleno => ROJO
            verificar(s.filtrarAlbergues(FiltroAlbergue.sinFiltros()).size() == 2, "sin filtros: 2");
            verificar(s.filtrarAlbergues(new FiltroAlbergue(1, null, null, null)).size() == 1, "con cupo: solo A2");
            verificar(s.filtrarAlbergues(new FiltroAlbergue(null, "olivos", null, null)).get(0).getId().equals("A2"), "distrito");
            verificar(s.filtrarAlbergues(new FiltroAlbergue(null, null, NivelSemaforo.ROJO, null)).get(0).getId().equals("A1"), "ROJO");
            verificar(s.filtrarAlbergues(new FiltroAlbergue(null, null, null, TipoRecurso.AGUA)).size() == 2, "ninguno tiene agua");
            s.registrarRecurso("A2", agua(50));
            verificar(s.filtrarAlbergues(new FiltroAlbergue(null, null, null, TipoRecurso.AGUA)).size() == 1, "solo A1 sin agua");
        });
        prueba("consultarDisponibilidad excluye el albergue indicado", () -> {
            AlbergueService s = servicioConDosAlbergues();
            verificar(s.consultarDisponibilidad("A1").size() == 1, "solo A2");
            verificar(s.consultarAlbergue("a2").isPresent(), "consultar sin distinguir mayúsculas");
        });

        // ------------------------------------------------------------------
        System.out.println("\n[Reconstrucción del estado desde MySQL]");
        prueba("reconstruir el estado como la carga desde MySQL conserva códigos, subtipos y contador", () -> {
            // Así arma RepositorioMySQL cada albergue: constructor + contador guardado + alojar() con el código guardado
            Albergue norte = new Albergue("A2", "Refugio Norte", "Los Olivos", "Colegio", 5, 40);
            norte.restaurarSiguienteNumero(7);
            DamnificadoMenor menor = new DamnificadoMenor("30000002", "Ana Ruiz", 8, false, "30000003", "Luz Ruiz", "madre");
            menor.asignarId("REFNO-00002");
            DamnificadoVulnerable vul = new DamnificadoVulnerable("30000004", "Mario Díaz", 71, false, "Diabetes", false, true);
            vul.asignarId("REFNO-00005");
            vul.setAtendido(true);
            verificar(norte.alojar(menor) && norte.alojar(vul), "ambos se alojan");
            verificar(menor.getId().equals("REFNO-00002") && vul.getId().equals("REFNO-00005"), "se conservan los códigos guardados");

            AlbergueService s = new AlbergueService();
            s.reemplazarAlbergues(List.of(norte));
            Damnificado nuevo = general(30);
            s.registrarIngreso("A2", nuevo);
            verificar(nuevo.getId().equals("REFNO-00007"), "el contador guardado manda: se esperaba REFNO-00007 y fue " + nuevo.getId());
            verificar(((DamnificadoVulnerable) norte.buscarDamnificadoPorId("REFNO-00005").get()).isAtendido(), "datos del vulnerable");
            verificar(s.buscarPorId("A2").get().getEstadoSemaforo() != null, "el semáforo se recalcula al cargar");
        });
        prueba("un lote leído de la base no se fusiona con otro igual y debe traer su id", () -> {
            Albergue a = new Albergue("A1", "Refugio Central", "Lima", 5);
            Recurso lote1 = agua(10);
            lote1.setId(1);
            Recurso lote2 = agua(20);
            lote2.setId(2);
            a.incorporarRecursoGuardado(lote1);
            a.incorporarRecursoGuardado(lote2);
            verificar(a.getRecursos().stream().filter(r -> r.getTipo() == TipoRecurso.AGUA).count() == 2,
                    "cada fila de la tabla recurso es un lote propio");
            verificar(a.getCantidadTotal(TipoRecurso.AGUA) == 30, "el stock total suma ambos lotes");
            esperarExcepcion(() -> a.incorporarRecursoGuardado(agua(5)), "un lote sin id no viene de la base");
        });
        prueba("Recurso y RegistroAsignacion aceptan su id de la base una sola vez", () -> {
            Recurso r = agua(10);
            verificar(r.getId() == 0, "un lote nuevo no tiene id");
            r.setId(15);
            verificar(r.getId() == 15, "id asignado");
            boolean rechazado = false;
            try {
                r.setId(16);
            } catch (IllegalStateException e) {
                rechazado = true;
            }
            verificar(rechazado, "no se puede cambiar el id de un lote guardado");
            RegistroAsignacion reg = new RegistroAsignacion("A1", "REFCE-00001", "12345678", "Ana", "Agua", "litros", 15);
            esperarExcepcion(() -> reg.setId(0), "el id debe ser positivo");
            reg.setId(3);
            verificar(reg.getId() == 3, "id de la constancia");
        });
        prueba("reemplazarAlbergues con IDs o DNI repetidos falla sin alterar el estado", () -> {
            AlbergueService s = servicioConDosAlbergues();
            List<Albergue> malos = new ArrayList<>();
            malos.add(new Albergue("Z", "Z1", "d", 3));
            malos.add(new Albergue("z", "Z2", "d", 3));
            esperarExcepcion(() -> s.reemplazarAlbergues(malos), "ID repetido");
            verificar(s.getAlbergues().size() == 2 && s.buscarPorId("A1").isPresent(), "el estado original sigue intacto");

            Albergue p = new Albergue("P", "P", "d", 3);
            Albergue q = new Albergue("Q", "Q", "d", 3);
            p.alojar(new DamnificadoGeneral("50000001", "Uno", 30, false));
            q.alojar(new DamnificadoGeneral("50000001", "Uno de nuevo", 30, false));
            esperarExcepcion(() -> s.reemplazarAlbergues(List.of(p, q)), "DNI repetido en la red");
            verificar(s.getAlbergues().size() == 2, "sigue intacto");
        });

        // ------------------------------------------------------------------
        // ------------------------------------------------------------------
        System.out.println("\n[Correcciones de la auditoría]");
        prueba("dos albergues con el mismo prefijo de códigos se rechazan", () -> {
            AlbergueService s = new AlbergueService();
            s.registrarAlbergue(new Albergue("C1", "Refugio Central", "Lima", 10));
            esperarExcepcion(() -> s.registrarAlbergue(new Albergue("C2", "Refugio Centro", "Lima", 10)),
                    "REFCE ya está en uso");
            verificar(s.getAlbergues().size() == 1, "no se agregó el segundo albergue");
        });

        prueba("tras recargar desde la base no se reutiliza el código de quien ya salió", () -> {
            AlbergueService s = new AlbergueService();
            s.registrarAlbergue(new Albergue("S1", "San Miguel", "Lima", 10));
            for (int i = 0; i < 3; i++) {
                s.registrarIngreso("S1", general(30));
            }
            Albergue a = s.buscarPorId("S1").get();
            String ultimo = a.getDamnificados().get(2).getId();
            verificar(ultimo.equals("SANMI-00003"), "el tercero es SANMI-00003");
            s.registrarSalida("S1", ultimo);

            // Recarga simulada como la hace RepositorioMySQL: el contador sale de la columna
            // siguiente_numero_damnificado y cada persona trae su código guardado
            Albergue recargado = new Albergue("S1", "San Miguel", "Lima", 10);
            recargado.restaurarSiguienteNumero(a.getSiguienteNumeroDamnificado());
            for (Damnificado d : a.getDamnificados()) {
                recargado.alojar(d);
            }
            AlbergueService s2 = new AlbergueService();
            s2.reemplazarAlbergues(List.of(recargado));
            Damnificado nuevo = general(40);
            s2.registrarIngreso("S1", nuevo);
            verificar(nuevo.getId().equals("SANMI-00004"), "se esperaba SANMI-00004 y fue " + nuevo.getId());
        });

        prueba("un recurso con cantidad NaN, nombre o unidad vacíos se rechaza", () -> {
            esperarExcepcion(() -> new Recurso(TipoRecurso.AGUA, "Agua", "litros", Double.NaN, null), "NaN");
            esperarExcepcion(() -> new Recurso(TipoRecurso.AGUA, " ", "litros", 5, null), "nombre vacío");
            esperarExcepcion(() -> new Recurso(TipoRecurso.AGUA, "Agua", null, 5, null), "unidad null");
            esperarExcepcion(() -> new Recurso(null, "Agua", "litros", 5, null), "tipo null");
            Recurso r = agua(10);
            esperarExcepcion(() -> r.actualizar(Double.POSITIVE_INFINITY, null), "infinito");
            esperarExcepcion(() -> r.descontar(Double.NaN), "descontar NaN");
            verificar(r.getCantidadDisponible() == 10, "el stock no cambió");
        });

        prueba("el resumen de la red cuenta albergues por estado", () -> {
            AlbergueService s = servicioConDosAlbergues();
            s.registrarIngreso("A1", general(30));
            s.registrarIngreso("A1", general(30)); // A1 lleno (2/2) => ROJO
            AlbergueService.ResumenRed r = s.resumenRed();
            verificar(r.albergues() == 2 && r.ocupacion() == 2 && r.capacidad() == 7, "totales");
            verificar(r.rojos() >= 1 && r.peorEstado() == NivelSemaforo.ROJO, "peor estado ROJO");
            verificar(r.verdes() + r.amarillos() + r.rojos() == 2, "suma de estados");
        });

        prueba("la vista previa del reparto coincide con el reparto real y no toca el stock", () -> {
            AlbergueService s = servicioConDosAlbergues();
            s.registrarIngreso("A2", general(30));
            s.registrarIngreso("A2", general(70));
            Albergue a2 = s.buscarPorId("A2").get();
            Recurso pan = new Recurso(TipoRecurso.ALIMENTO, "Pan", "u", 5, null);
            s.registrarRecurso("A2", pan);
            AsignacionRecurso asig = new AsignacionRecurso(s);
            List<AsignacionRecurso.EntregaPlanificada> plan = asig.previsualizar(a2, pan, 3, 2);
            verificar(pan.getCantidadDisponible() == 5 && asig.getHistorial().isEmpty(), "la vista previa no modifica nada");
            List<RegistroAsignacion> hechas = asig.asignar(a2, pan, 3, 2);
            verificar(plan.size() == hechas.size(), "mismo número de entregas");
            for (int i = 0; i < plan.size(); i++) {
                verificar(plan.get(i).damnificado().getId().equals(hechas.get(i).getIdDamnificado())
                        && plan.get(i).cantidad() == hechas.get(i).getCantidad(), "misma persona y cantidad");
            }
        });

        prueba("deshacer el último reparto devuelve el stock y borra sus constancias", () -> {
            AlbergueService s = servicioConDosAlbergues();
            s.registrarIngreso("A2", general(30));
            Albergue a2 = s.buscarPorId("A2").get();
            Recurso agua = agua(40);
            s.registrarRecurso("A2", agua);
            AsignacionRecurso asig = new AsignacionRecurso(s);
            verificar(!asig.puedeDeshacerUltimoReparto(), "sin repartos no hay nada que deshacer");
            asig.asignar(a2, agua, 15, 15);
            verificar(agua.getCantidadDisponible() == 25 && asig.getHistorial().size() == 1, "reparto hecho");
            verificar(asig.puedeDeshacerUltimoReparto(), "se puede deshacer");
            double devuelto = asig.deshacerUltimoReparto();
            verificar(devuelto == 15 && agua.getCantidadDisponible() == 40, "stock restaurado");
            verificar(asig.getHistorial().isEmpty() && !asig.puedeDeshacerUltimoReparto(), "constancias retiradas, una sola vez");
            esperarExcepcion(asig::deshacerUltimoReparto, "no se deshace dos veces");
        });

        prueba("la alerta de recurso faltante indica qué recurso falta", () -> {
            AlbergueService s = servicioConDosAlbergues();
            s.registrarIngreso("A1", general(30));
            List<Alerta> alertas = s.evaluarRecursos(s.buscarPorId("A1").get());
            verificar(alertas.stream().anyMatch(a -> a.recurso() == TipoRecurso.ALIMENTO), "ALIMENTO");
            verificar(alertas.stream().anyMatch(a -> a.recurso() == TipoRecurso.MEDICINA), "MEDICINA");
            verificar(s.validarMinimosSphere(s.buscarPorId("A1").get()).stream()
                    .anyMatch(a -> a.codigo().equals("AGUA") && a.recurso() == TipoRecurso.AGUA), "AGUA");
        });

        System.out.println("\n[Rendimiento (RNF-02)]");
        prueba("calcular prioridad y repartir con 2000 ocupantes tarda menos de 5 s", () -> {
            AlbergueService s = new AlbergueService();
            s.registrarAlbergue(new Albergue("G", "Grande", "d", "Estadio", 2000, 10000));
            for (int i = 0; i < 2000; i++) {
                int edad = (i % 3 == 0) ? 70 : (i % 3 == 1 ? 4 : 30);
                s.registrarIngreso("G", new DamnificadoGeneral(String.format("%08d", 60000000 + i), "P" + i, edad, i % 50 == 0));
            }
            Albergue g = s.buscarPorId("G").get();
            Recurso pan = new Recurso(TipoRecurso.ALIMENTO, "Pan", "u", 5000, null);
            s.registrarRecurso("G", pan);
            AsignacionRecurso asig = new AsignacionRecurso(s);
            long t0 = System.nanoTime();
            asig.asignar(g, pan, 1500);
            asig.asignar(g, pan, 1500); // la 2.ª ronda además consulta el historial
            double segundos = (System.nanoTime() - t0) / 1e9;
            verificar(segundos < 5.0, "tardó " + segundos + " s");
        });

        System.out.println("\n=== RESULTADO: " + exitosas + " exitosas, " + fallidas + " fallidas ===");
        if (fallidas > 0) {
            System.exit(1);
        }
    }

    private static boolean tieneAlerta(List<Alerta> alertas, String codigo, NivelSemaforo gravedad) {
        return alertas.stream().anyMatch(a -> a.codigo().equals(codigo) && a.gravedad() == gravedad);
    }
}
