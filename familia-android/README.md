# EasyOS Familia para Android desde Linux

Esta app va en el teléfono del familiar. No le asignes el papel de pantalla de inicio ni el de administrador del dispositivo. No hace falta restablecerlo.

Para compilar en Linux necesitas Bash, OpenJDK 17 o posterior, OpenSSL, zip y las herramientas de línea de comandos de Android. Desde la raíz del proyecto, ajusta la ruta a tu SDK y ejecuta estos pasos.

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
export PATH="$ANDROID_SDK_ROOT/cmdline-tools/latest/bin:$ANDROID_SDK_ROOT/platform-tools:$PATH"
sdkmanager "platform-tools" "platforms;android-36" "build-tools;35.0.0"
bash familia-android/build.sh
adb devices -l
```

Comprueba el modelo de tu teléfono de gestión y sustituye SERIE por su identificador.

```bash
adb -s SERIE install -r familia-android/familia.apk
```

Conserva la carpeta local de firma de Familia en un lugar seguro. Si Android rechaza la firma, busca la clave con la que se instaló antes. Desinstalar puede hacerte perder los datos locales.

En **Medicinas**, pulsa **Añadir medicina**. Elige la foto de la pastilla o de la caja y marca las horas indicadas. Puedes cambiar cada hora o añadir otra. Al guardar verás una fila por toma. Toca una fila para editar solo esa toma. Comprueba el estado de sincronización de la foto antes de contar con ella en el otro móvil.

En el teléfono de la persona mayor, abre **Más cosas** para acceder a **Internet** y **YouTube**. Si falta YouTube, se abre su página en el navegador integrado. Para cambiar qué botones aparecen, mantén pulsada la fecha cuatro segundos y entra en **Familia → Funciones**. Si falta espacio, oculta un botón opcional. Elegir el navegador para los enlaces de otras apps es un ajuste independiente.

## Videollamada entre dos Android

Configura la misma nube HTTPS y vincula los móviles en **Apps de su móvil** con el código que muestra el panel Familia. Mantén los códigos en privado.

1. En Familia 2.2 para Android, elige el perfil, abre **Videollamadas y ayuda** y toca **Crear mi clave**. Anota la clave de 24 caracteres y pulsa **Guardar**. Cada familiar debe crear su propia clave desde su móvil.
2. En EasyOS 3.4, abre **Llamar → Videollamada → Añadir familiar**, escribe un nombre y la clave de esa persona y guarda. Si no encuentras Videollamada, comprueba primero la nube y la vinculación.
3. Pulsa el nombre o la foto para llamar. En el otro teléfono puedes contestar o rechazar. Permite la cámara y el micrófono cuando quieras participar. Pulsa **Colgar** para terminar.
4. En **Fotos, nombres y ajustes**, comprueba los permisos y usa **Probar el timbre**. Si pierdes un teléfono, elimina su vínculo y crea otro.

Se necesita WebView actualizado y Supabase Realtime con Broadcast habilitado. La señalización pasa por el servidor de la familia. WebRTC intenta conectar directamente y usa el servicio STUN de Google para descubrir la dirección de red. Algunas redes impiden la conexión. La recepción con pantalla apagada depende de los permisos y de los ajustes del dispositivo. Prueba ambos móviles antes de confiar en los avisos.
