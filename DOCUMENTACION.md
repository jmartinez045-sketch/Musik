# Documentación de la Práctica Final — Musik (Android)

**Asignatura:** Aplicaciones para dispositivos móviles (UCAM — Grado en Ingeniería Informática)  
**Aplicación:** Musik — Reproductor musical con catálogo en la nube, modo offline, Jam en red local, gráficos y sensores.

---

## 1. Introducción
**Musik** es una aplicación Android nativa desarrollada en **Kotlin** con **Jetpack Compose** y **Material 3**. Permite a los usuarios autenticarse (contra servidor remoto o localmente mediante Room), explorar un catálogo musical, buscar y ordenar canciones, gestionar playlists y favoritos, descargar pistas para reproducción offline, sincronizar reproducción en red local (*Jam*), consultar estadísticas visuales y controlar la reproducción mediante sensores del dispositivo.

---

## 2. Diseño de la Aplicación
La aplicación sigue la arquitectura recomendada por Android (**MVVM + Repository + Inyección de Dependencias**):

```
UI (Jetpack Compose + Navigation Compose)
   ↓  (observa StateFlow / envía eventos)
ViewModel (MusikViewModel)
   ↓
Repository (MusikRepository)
   ├── Fuente remota: Retrofit + OkHttp (MusikApiService)
   └── Fuente local: Room (MusikDatabase / MusikDao) + EncryptedSharedPreferences (TokenStore)
```

### Pantallas implementadas (Navigation Compose — 9 destinos)
1. **`login` (`LoginScreen`)**: Inicio de sesión con validación, indicador de carga y acceso a registro.
2. **`register` (`RegisterScreen`)**: Registro de usuario local persistido en Room con contraseña cifrada (SHA-256).
3. **`library` (`LibraryScreen`)**: Pantalla de inicio con buscador, ordenación, filtro offline y lista adaptativa (`LazyColumn` en móvil, `LazyVerticalGrid` en pantallas anchas).
4. **`playlists` (`PlaylistsScreen`)**: Creación, renombrado, borrado, descarga y reproducción de playlists.
5. **`song_detail/{songId}` (`SongDetailScreen`)**: Pantalla de detalle con paso de parámetro `songId: Int`, carátula, acciones y ficha técnica.
6. **`jam` (`JamScreen`)**: Sincronización en red local con dos modos: **Modo Altavoz (Unísono)** con pre-carga de buffer Wi-Fi, filtrado NTP por mediana y auto-calibración de latencia de códec, y **Playlist Compartida** para escuchar y controlar Play/Pause y cola entre todos.
7. **`stats` (`AdvancedFeaturesScreen`)**: Estadísticas visuales (tarjetas KPI y gráficos personalizados con `Canvas`) y sensor acelerómetro en tiempo real (*Shake-to-Skip*).
8. **`youtube` (`YoutubeAdminScreen`)**: Cola de descarga desde YouTube (solo administradores).
9. **`settings` (`SettingsScreen`)**: Perfil de usuario, estado de permisos (`POST_NOTIFICATIONS`), selector de salida de audio, Bass Boost y ecualizador de bandas.

### Diseño adaptativo
- En pantallas compactas (`< 600 dp`), la navegación usa `NavigationBar` inferior y `LazyColumn`.
- En pantallas medianas/expandidas (`>= 600 dp`, tablets o apaisado), la interfaz cambia automáticamente a `NavigationRail` lateral, `LazyVerticalGrid` adaptativa en la biblioteca y disposición en dos columnas en `SongDetailScreen` y `AdvancedFeaturesScreen`.

---

## 3. Base de Datos Empleada
Se utiliza **Room** (`MusikDatabase`, versión 2) con tres entidades principales:
- **`songs` (`SongEntity`)**: Almacena el catálogo de canciones (`id`, `titulo`, `artista`, `archivoNombre`, `formato`, `tamanoBytes`, `esFavorita`, `urlStream`, `urlPortada`, `localFilePath`). Permite el modo offline conservando rutas locales al sincronizar.
- **`playlists` (`PlaylistEntity`)**: Almacena las listas de reproducción y la lista de favoritos (`id`, `nombre`, `esFavoritos`, `totalCanciones`, `cancionIdsCsv`).
- **`local_users` (`LocalUserEntity`)**: Almacena usuarios registrados localmente (`id`, `username`, `email`, `passwordHash`, `createdAt`) para permitir registro y acceso sin depender exclusivamente del servidor externo.

Adicionalmente, `TokenStore` utiliza `EncryptedSharedPreferences` (AES-256) para guardar el token de sesión de forma segura.

---

## 4. División del Trabajo
Práctica desarrollada de forma **individual**, asumiendo el diseño de arquitectura, implementación de interfaz Compose, capa de datos (Room + Retrofit), reproductor Media3, sensores, documentación y control de versiones.

---

## 5. Desarrollo de la Aplicación
El desarrollo se organizó por capas:
1. **Inyección de dependencias (`di/AppContainer.kt`)**: Interfaz `AppContainer` y `DefaultAppContainer` inicializados en `MusikApplication`, desacoplando la creación de `MusikRepository`, `OfflineDownloadManager`, `PlayerController`, `AudioEffectsController`, `JamManager` y `ShakeDetector`.
2. **Capa de datos (`data/`)**: Integración de Retrofit con `kotlinx.serialization`, interceptores de autenticación en `NetworkModule`, persistencia reactiva con `Flow` en `MusikDao` y gestor de descargas offline.
3. **Multimedia y sensores (`player/`, `sensors/`)**: Reproducción en segundo plano con `Media3` (`ExoPlayer` + `MediaSessionService` + notificación multimedia), efectos de audio (`Equalizer`, `BassBoost`) y `ShakeDetector` basado en `SensorManager.TYPE_ACCELEROMETER`.
4. **Interfaz y navegación (`ui/`)**: Migración a `NavHost` con `MusikRoutes`, pantallas de registro, detalle parametrizado, estadísticas/sensores y perfil adaptativo.

---

## 6. Problemas Encontrados y Soluciones
- **Ausencia de endpoint de registro en la API remota**: Se resolvió implementando `LocalUserEntity` en Room con hash SHA-256 y un catálogo de demostración inicial cuando la biblioteca está vacía, permitiendo probar todo el flujo Login/Registro sin requerir servidor activo.
- **Navegación sin parámetros ni `NavHost` en la versión inicial**: Se refactorizó `MainActivity` para usar `NavHost` con `MusikRoutes` y `navArgument("songId")`, manteniendo el estado de las pestañas con `saveState`/`restoreState`.
- **Desfase variable entre canciones en Jam Wi-Fi**: Cada códec (MP3/FLAC) y dispositivo tarda un tiempo distinto en iniciar el stream. Se implementó una fase de pre-carga (`prepareSingleSongForJam`), filtrado de muestras NTP con menor RTT y mediana, controlador proporcional de velocidad (`0.92x..1.08x`) y auto-calibración dinámica de latencia tras cada `seekTo`. Además se separó **Modo Altavoz (unísono estricto)** de **Playlist Compartida (control colaborativo)**.
- **Diseño móvil pulido**: Se aplicaron las directrices de la skill `mobile-design` (paleta OLED de alto contraste, objetivos táctiles mínimos de 48 dp, feedback háptico, etiquetas cortas en barra de navegación y bordes sutiles en tarjetas).

---

## 7. Puntos Fuertes y Puntos Débiles
### Puntos fuertes
- Arquitectura MVVM limpia con `AppContainer`, `Repository` y `Room` reactivo mediante `Flow`.
- Múltiples funcionalidades avanzadas reales: reproductor `Media3` en segundo plano, ecualizador hardware, gráficos propios con `Canvas`, acelerómetro en vivo, notificaciones y Jam LAN.
- Interfaz Material 3 adaptativa (`NavigationRail` + `LazyVerticalGrid` en pantallas anchas).

### Puntos débiles
- El registro de usuarios es local (Room) y no sincroniza cuentas nuevas contra el servidor PHP remoto.
- No se incluyen tests instrumentados de UI en `androidTest` (la verificación se realiza mediante compilación y pruebas manuales en emulador/dispositivo).

---

## 8. Conclusiones y Vías Futuras
El desarrollo de **Musik** ha permitido consolidar el ciclo completo de una aplicación Android moderna: Jetpack Compose, Material 3, Navigation Compose, Room, Retrofit, Media3, permisos en tiempo de ejecución y sensores.

**Vías futuras:**
- Añadir endpoint de registro remoto en la API PHP.
- Incorporar exportación/importación de playlists y caché de letras sincronizadas.
- Ampliar la batería de pruebas unitarias e instrumentadas con Compose UI Testing.

---

## 9. Uso de la IA
Se ha utilizado asistencia de IA durante el desarrollo como herramienta de apoyo para:
- Auditar los requisitos de la práctica frente al código existente.
- Estructurar el contenedor de inyección de dependencias (`AppContainer`), el grafo de `Navigation Compose` con paso de parámetros y los gráficos `Canvas` / integración de `SensorManager`.
- Redactar y revisar la documentación técnica del proyecto.
