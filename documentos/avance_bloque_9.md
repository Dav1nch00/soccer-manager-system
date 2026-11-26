# Avance Bloque 9 - Interfaz Gráfica para Clientes

## 1. Objetivo del Bloque

Implementar una interfaz gráfica sencilla pero práctica para los clientes del Soccer Manager System, reemplazando la interfaz de consola (CLI) por una aplicación gráfica basada en Swing (incluido en el JDK, sin dependencias externas adicionales).

## 2. Archivos Creados (7 archivos Java)

Todos los archivos se encuentran en:
`client-app\src\main\java\com\soccermanager\client\ui\`

| # | Archivo | Descripción |
|---|---------|-------------|
| 1 | ClienteGUI.java | Punto de entrada Swing. Inicia el diálogo de login y abre el panel principal tras autenticación. |
| 2 | VentanaLogin.java | Diálogo de autenticación con campos de usuario/contraseña. Usa SwingWorker para llamadas asíncronas. |
| 3 | PanelPrincipal.java | Ventana principal con JTabbedPane (4 pestañas): Mi Plantilla, Centro de Scouting, Pizarra Táctica, Resultados y Tabla. |
| 4 | PanelPlantilla.java | Vista de plantilla con JTable mostrando todos los jugadores con sus atributos, energía y estado. |
| 5 | PanelScouting.java | Informe de inteligencia del rival: formación, estilo, racha, medias por línea y jugador estrella. |
| 6 | PanelPizarra.java | Pizarra táctica visual con campo de fútbol, 11 titulares y 11 suplentes, controles de formación y estrategia. |
| 7 | PanelResultados.java | Resultados de la jornada y tabla de posiciones usando JSplitPane. |

## 3. Características Implementadas

### 3.1 Pizarra Táctica Visual (PanelPizarra.java)
- Campo de fútbol: Fondo verde con líneas blancas, círculo central, áreas de penal, áreas de meta y porterías dibujadas con Graphics2D.
- 11 Titulares: Cada jugador aparece como un panel con dorsal y nombre, posicionado según su rol en el campo (portero, defensas, medios, delanteros).
- 11 Suplentes: Panel lateral derecho con todos los jugadores no titulares.
- Colores de estado por borde: Verde = disponible y titular, Rojo = lesionado/sancionado (no disponible), Gris = suplente.
- Controles de configuración: Dropdown de Formación (4-4-2, 4-3-3, 3-5-2, 5-3-2, 4-2-3-1) y Estrategia (Posesión, Contraataque, Presión Alta, Bloque Bajo).
- Información en tiempo real: Titulares X/11, Suplentes X/11, Formación activa, Estrategia activa.
- Botón Simular: Envía el plan táctico al servidor y gestiona cuenta regresiva de 60 segundos en modo multijugador.

### 3.2 Llamadas Asíncronas
Todas las vistas utilizan SwingWorker para ejecutar llamadas al servidor sin bloquear la interfaz gráfica.

### 3.3 Reutilización de Código Existente
Todas las vistas reutilizan la clase MotorConexion existente para la comunicación REST con el servidor.

## 4. Errores Encontrados y Soluciones

### Error 1: Constructor JDialog Inválido
**Archivo**: PanelPizarra.java  
**Síntoma**: `no suitable constructor found for JDialog(java.awt.Window, java.lang.String, boolean)`  
**Causa**: El constructor `JDialog(Window, String, boolean)` no existe en Java Swing. Se debe usar `Dialog.ModalityType` en lugar de `boolean`.  
**Solución**: Cambiar de `new JDialog(owner, "Cuenta Regresiva", true)` a `new JDialog(owner, "Cuenta Regresiva", java.awt.Dialog.ModalityType.APPLICATION_MODAL)`.  
Además, se agregó validación para el caso donde `SwingUtilities.getWindowAncestor(this)` devuelve `null`:
```java
Window owner = SwingUtilities.getWindowAncestor(this);
if (owner == null) {
    owner = new Frame();
}
```

### Error 2: Array de Columnas Truncado
**Archivo**: PanelPizarra.java  
**Síntoma**: El array de columnas de la tabla estaba incompleto: `{"#", "Dorsal", "Nombre", "Posici`  
**Causa**: Error durante la inserción múltiple de código que truncó el array.  
**Solución**: Reescribir el array completo:
```java
String[] columnas = {"#", "Dorsal", "Nombre", "Posicion", "Media", "Energia", "Estado"};
```

### Error 3: Dependencia de Maven (common-dto no instalado)
**Síntoma**: `Could not find artifact com.soccermanager:common-dto:jar:1.0.0-SNAPSHOT`  
**Causa**: El módulo `common-dto` no estaba instalado en el repositorio local de Maven.  
**Solución**: Ejecutar `mvn install -DskipTests` desde el directorio raíz del proyecto para instalar todos los módulos.

### Error 4: Sintaxis de Comando Maven exec:java
**Síntoma**: `Unknown lifecycle phase ".mainClass=com.soccermanager.server.ServidorApp"`  
**Causa**: El parámetro `-Dexec.mainClass` se colocó incorrectamente en el comando.  
**Solución**: Configurar `exec-maven-plugin` en los pom.xml de `server-app` y `client-app` con el `mainClass` correspondiente, permitiendo ejecutar con `mvn exec:java -pl <modulo>`.

## 5. Configuración Agregada a pom.xml

### server-app/pom.xml
Se agregó el bloque `<build>` con `exec-maven-plugin`:
```xml
<build>
    <plugins>
        <plugin>
            <groupId>org.codehaus.mojo</groupId>
            <artifactId>exec-maven-plugin</artifactId>
            <version>3.7.0</version>
            <configuration>
                <mainClass>com.soccermanager.server.ServidorApp</mainClass>
            </configuration>
        </plugin>
    </plugins>
</build>
```

### client-app/pom.xml
Se agregó el bloque `<build>` con `exec-maven-plugin`:
```xml
<build>
    <plugins>
        <plugin>
            <groupId>org.codehaus.mojo</groupId>
            <artifactId>exec-maven-plugin</artifactId>
            <version>3.7.0</version>
            <configuration>
                <mainClass>com.soccermanager.client.ui.ClienteGUI</mainClass>
            </configuration>
        </plugin>
    </plugins>
</build>
```

## 6. Cómo Ejecutar el Proyecto

### Prerrequisitos
- Java JDK 25 (o superior) instalado
- Apache Maven 3.10.1 (o superior) instalado
- Variables de entorno PATH configuradas para Java y Maven

### Paso 1: Instalar módulos
```powershell
cd C:\Users\davin\Desktop\estudio\semestre 10\arq. clie. ser\proyecto_final\soccer-manager-system
mvn install -DskipTests
```

### Paso 2: Ejecutar Servidor (Terminal 1)
```powershell
mvn exec:java -pl server-app
```

### Paso 3: Ejecutar Cliente (Terminal 2 - nueva ventana)
```powershell
mvn exec:java -pl client-app
```

## 7. Estado Actual

| Componente | Estado |
|------------|--------|
| Interfaz de Login | Implementada y funcional |
| Ventana Principal con Pestañas | Implementada |
| Panel Mi Plantilla | Implementado |
| Panel Centro de Scouting | Implementado |
| Panel Pizarra Táctica Visual | Implementado |
| Panel Resultados y Tabla | Implementado |
| Comunicación con Servidor (REST) | Funcionando |
| Llamadas Asíncronas (SwingWorker) | Implementado |
| Compilación con Maven | Exitosa |
| Ejecución del Servidor | Verificada |
| Ejecución del Cliente | Verificado |

## 8. Próximos Pasos Sugeridos

1. Agregar selección manual de jugadores para la alineación (arrastrar y soltar en el campo)
2. Implementar edición directa de formación en el campo visual
3. Agregar notificaciones visuales cuando un jugador se lesiona o se sanciona
4. Mejorar el diseño con iconos en lugar de solo texto
5. Agregar validación en tiempo real de la formación seleccionada

---

**Fecha**: 19/11/2026  
**Autor**: Cline (Agente de IA)  
**Proyecto**: Soccer Manager System - Arquitectura Cliente-Servidor  
**Módulo**: client-app