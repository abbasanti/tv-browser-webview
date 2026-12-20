# Navegador Web para Android TV (Multi-pestañas + APK en GitHub)

Navegador web nativo en Kotlin optimizado para **Android TV** y **Google TV**, con gestión de múltiples pestañas estilo Chrome para Android y compilación automática en **GitHub Actions**.

- **Enviar links desde el celular**: botón 📱 en la barra superior.

## Enviar un link del celular a la tele

1. En la tele, tocá el botón 📱. Aparece un código QR y la dirección (por ejemplo `http://192.168.1.50:8080`).
2. Con el celular en la misma wifi, escaneá el QR. Se abre una página: pegá el link (o escribí una búsqueda) y tocá "Enviar a la TV".
3. El link se abre en una pestaña nueva de la tele.

La app tiene que estar abierta en la tele para recibir el link. El código de acceso (`k=`) se genera una vez y queda guardado; cualquiera en tu wifi sin ese código no puede mandar links.

### Compartir desde cualquier app del celular

La dirección con el código acepta pedidos GET, así que se puede automatizar:

`http://IP-DE-LA-TV:8080/open?k=CODIGO&url=LINK`

Con una app como *HTTP Shortcuts* (Android) o un atajo de *Atajos* (iPhone) podés armar un acceso directo que aparezca en el menú "Compartir" y mande el link actual a esa dirección.

## Pestañas

En el selector de pestañas, **OK** abre la pestaña y **mantener OK** abre un menú con: Abrir, Cerrar pestaña, Cerrar las demás y Cancelar.
