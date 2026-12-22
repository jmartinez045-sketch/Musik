<img src="docs/icono.png" alt="Icono de Musik" width="96">

# Musik

Reproductor de música para Android. Práctica final de Aplicaciones para dispositivos móviles (Grado en Ingeniería Informática, UCAM).

## Funcionalidades

- Inicio de sesión y registro
- Biblioteca con búsqueda, ordenación y filtro de canciones descargadas
- Detalle de canción, favoritos y playlists
- Reproducción en segundo plano con notificación multimedia
- Descarga de canciones para escucharlas sin conexión
- Jam: reproducción sincronizada entre móviles de la misma red Wi-Fi
- Estadísticas con gráficos propios y acelerómetro (agitar para pasar de canción)
- Perfil, salida de audio, refuerzo de graves y ecualizador

## Tecnologías

Kotlin, Jetpack Compose, Material 3, Navigation Compose, Room, Retrofit, Media3 y Coil.

## Estructura

```
app/src/main/java/com/kronometro/musik/
├── data/          Repositorio y fuentes de datos
│   ├── auth/      Sesión cifrada
│   ├── local/     Room: entidades, DAO y base de datos
│   ├── offline/   Descargas
│   └── remote/    API con Retrofit
├── di/            Contenedor de dependencias
├── jam/           Sincronización en red local
├── player/        Reproducción y efectos de audio
├── sensors/       Acelerómetro
└── ui/            MusikApp y MusikViewModel
    ├── components/  Componentes reutilizables
    ├── navigation/  Rutas y navegación de acceso
    ├── screens/     Pantallas
    └── theme/       Colores, tipografía y formas
```

La app sigue el patrón MVVM: UI → ViewModel → Repository → fuente de datos (Room o API).

## Ejecución

1. Abre la carpeta del proyecto en Android Studio.
2. Espera a que termine la sincronización de Gradle.
3. Ejecuta la configuración `app` en un emulador o móvil con Android 7.0 (API 24) o superior.

El registro y el primer inicio de sesión necesitan conexión con el servidor de Musik.

## Documentación

- [Documentación de la práctica](docs/DOCUMENTACION.md)
- [Guía de la API](docs/guia_api.txt)
