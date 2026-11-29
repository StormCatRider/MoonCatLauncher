<div align="center">
  <img src="branding/logo-source.png" width="140" alt="Moon Cat Launcher">
  <h1>Moon Cat Launcher</h1>
  <p><b>Minimalismo, privacidad y libertad.</b><br><i>Minimalism, privacy and freedom.</i></p>
  <p>
    <img src="https://img.shields.io/badge/Android-9%2B-C4B5FD?style=flat-square&logo=android&logoColor=white" alt="Android 9+">
    <img src="https://img.shields.io/badge/Kotlin%20%2B%20Compose-15182E?style=flat-square&logo=kotlin&logoColor=C4B5FD" alt="Kotlin + Compose">
    <img src="https://img.shields.io/badge/license-GPL--3.0-C4B5FD?style=flat-square" alt="GPL-3.0">
  </p>
</div>

---

## Español

Moon Cat Launcher es un launcher para Android, minimalista y centrado en la privacidad, en español e inglés. Es un proyecto propio escrito desde cero en Kotlin y Jetpack Compose (no es un fork). No tiene permiso de Internet ni de ubicación, ni cuentas, publicidad, analítica o telemetría.

### Funciones

- **Inicio:** solo texto por defecto, o iconos originales, monocromos o solo iconos. Se ajusta por página, carpeta, app o elemento; manda el ajuste más concreto.
- **Carpetas anidadas:** con nombre y subcarpetas. Se abren dentro del inicio, en ventana emergente o a pantalla completa. Pueden protegerse con el bloqueo de pantalla.
- **Arrastrar y soltar:** en "Reorganizar inicio", al soltar sobre una app se crea una carpeta; sobre una carpeta, el elemento entra en ella; arriba o abajo, cambia el orden.
- **Páginas y widgets:** varias páginas con nombre, más una página de widgets a la izquierda, con vista previa al elegirlos. La tecla Inicio abre la página que elijas. Antes de elegir un widget se muestra un aviso de privacidad.
- **Cajón de apps:**
  - Vista en lista, o en cuadrícula de 3 a 12 columnas, con o sin nombres.
  - Tamaño de icono y de texto ajustables, y cuatro estilos de icono: originales, monocromos, temáticos o círculo.
  - Categorías automáticas y propias, e índice A–Z.
  - Apps recientes; al buscar, la app se abre sola si es el único resultado.
- **Búsqueda local:** apps, contactos (opcional), notas, tareas y nombres de archivo en carpetas que autorices. Nunca lee el contenido de los archivos. La búsqueda web solo se hace si la pides.
- **Barra inferior:** hasta 6 apps sin nombre ni fondo al pie del inicio, iguales en todas las páginas, con tamaño y estilo de icono propios.
- **Atajos:** deslizar arriba/abajo, doble toque, deslizar con dos dedos y tocar el reloj o la fecha pueden abrir la app que elijas.
- **Fondo de pantalla:** muestra el fondo de Android, se puede oscurecer y permite elegir una imagen desde Moon Cat.
- **Fuentes:** nueve tipografías incluidas con licencia SIL OFL, una para el inicio y otra para el cajón.
- **Paquetes de iconos:** compatibles con los de formato ADW/Nova.
- **Temas:** 16 incluidos (Lunar, Claro, AMOLED, nocturnos, pastel, vivos y Transparente) y hasta 50 propios. Se pueden previsualizar, editar, duplicar, importar y exportar; los archivos importados se validan.
- **Productividad:**
  - Notas y tareas con fecha.
  - Calendario mensual.
  - Pomodoro, con la alarma de tu app de reloj.
  - Modo enfoque por sesión u horario, que también admite horarios que cruzan la medianoche.
- **Privacidad:**
  - Inspector de permisos en lenguaje sencillo.
  - Protección de ajustes, carpetas y apps con el bloqueo de pantalla.
  - Apps ocultas.
  - Respaldo local cifrado (AES-256-GCM con PBKDF2 de 600 000 iteraciones).
- **Accesibilidad:** nombres para lectores de pantalla, áreas táctiles de 48 dp y opción de reducir animaciones.

Las restricciones de Moon Cat solo aplican dentro del launcher: no es un firewall ni un bloqueo del sistema.

> **Estado:** versión 1.0.0, reescrita desde cero. La lógica central tiene 40 pruebas unitarias que pasan. La primera compilación completa de Android se hará en GitHub Actions al subir el código. Después falta probarla en un teléfono.

### Compilar

Necesitas JDK 21 y el SDK de Android (API 37), con `ANDROID_HOME` apuntando al SDK.

```sh
./gradlew testDebugUnitTest assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/`. En Windows usa `gradlew.bat`.

### Estructura

| Carpeta | Contenido |
|---|---|
| `app/src/main/java/app/mooncat/launcher/core/` | Lógica en Kotlin puro y probada: modelo, carpetas, temas, respaldo, enfoque, búsqueda |
| `.../data/` | Almacenamiento local, apps instaladas, iconos, contactos, índice de archivos |
| `.../system/` | Intents, widgets, biometría, servicio de accesibilidad, inspector de permisos |
| `.../ui/` | Pantallas en Compose: inicio, cajón, ajustes, productividad |
| `tools/strings.py` | Fuente única de los textos en español e inglés |

Los textos se editan en `tools/strings.py`. Después hay que ejecutar `python3 tools/strings.py`, que regenera `values/strings.xml` y `values-es/strings.xml`.

---

## English

Moon Cat Launcher is a minimal, privacy-focused Android launcher in Spanish and English, written from scratch in Kotlin and Jetpack Compose. It has no Internet or location permission, and no accounts, ads, analytics or telemetry.

**Highlights:**

- Text-only home with optional icon modes, set per page, folder or app.
- Nested folders that open inline, as a popup or full screen, and can be protected with the screen lock.
- Drag and drop to reorder or create folders.
- Named pages plus a widget page.
- List drawer, or a grid of 3–12 columns with or without names. Icon size, text size and four icon styles are adjustable.
- Local search across apps, optional contacts, notes, tasks and file names.
- Custom themes.
- Notes, tasks, calendar, Pomodoro and focus mode.
- Plain-language permission inspector, encrypted local backups and reduced motion.

**Build:** JDK 21 and Android SDK API 37, then run `./gradlew testDebugUnitTest assembleDebug`.

---

## Créditos y licencia · Credits and license

Moon Cat Launcher es un proyecto propio. Gracias a [mLauncher](https://github.com/CodeWorksCreativeHub/mLauncher) y [Olauncher](https://github.com/tanujnotes/Olauncher), que lo inspiraron.

*Moon Cat Launcher is its own project. Thanks to mLauncher and Olauncher, which inspired it.*

Distribuido bajo la [GNU General Public License v3.0](LICENSE). Las fuentes incluidas usan la SIL Open Font License 1.1 ([licencias](licenses/fonts/)). Consulta también la [política de privacidad](PRIVACY.md).
