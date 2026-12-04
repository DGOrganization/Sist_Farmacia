#!/usr/bin/env bash
# Arma la aplicación con su propio Java (no hace falta instalar Java en el equipo).
#   bash instalador/empaquetar.sh exe        -> instalador de Windows (.exe; requiere WiX 3 en Windows)
#   bash instalador/empaquetar.sh app-image  -> carpeta lista para usar (Windows, Linux o macOS)
# Antes: mvn -B package -DskipTests
set -euo pipefail
TIPO="${1:-app-image}"
cd "$(dirname "$0")/.."
VERSION=$(sed -n 's:.*<version>\([0-9.]*\)</version>.*:\1:p' pom.xml | head -1)
JAR="sist-farmacia-escritorio-${VERSION}.jar"
rm -rf target/instalador target/dist
mkdir -p target/instalador target/dist
cp "target/${JAR}" target/instalador/
# Plantillas que la aplicación copia a la carpeta de datos del usuario la primera vez.
cp Empresa.properties sistfarmacia.properties.ejemplo target/instalador/

# Módulos de Java que usa la aplicación (Swing, JDBC, pool de conexiones, Excel) más los datos
# regionales (meses en español) y el cifrado para conexiones seguras.
MODULOS=java.base,java.desktop,java.sql,java.naming,java.management,java.logging,java.xml,java.prefs,\
java.security.jgss,java.transaction.xa,jdk.localedata,jdk.crypto.ec,jdk.charsets,jdk.unsupported,jdk.accessibility

OPCIONES=(
  --name SistFarmacia
  --app-version "${VERSION}"
  --vendor "Sistema de Farmacia"
  --description "Sistema de Farmacia: ventas, inventario y caja"
  --input target/instalador
  --main-jar "${JAR}"
  --main-class Vista.Sesion
  --add-modules "${MODULOS}"
  --jlink-options "--strip-debug --no-man-pages --no-header-files --include-locales=es,en"
  --java-options "-Dfile.encoding=UTF-8"
  --dest target/dist
)
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) OPCIONES+=(--icon instalador/farmacia.ico) ;;
  Darwin) ;;
  *) OPCIONES+=(--icon instalador/farmacia.png) ;;
esac
if [ "${TIPO}" = "exe" ]; then
  OPCIONES+=(
    --type exe
    --win-menu --win-menu-group "Sistema de Farmacia"
    --win-shortcut --win-shortcut-prompt
    --win-dir-chooser
    --win-per-user-install
    # Mismo código en todas las versiones: instalar una nueva reemplaza la anterior.
    --win-upgrade-uuid 6f1d2a52-8c3e-4b7a-9d0e-2f6c1b5e7a41
  )
else
  OPCIONES+=(--type app-image)
fi
jpackage "${OPCIONES[@]}"
ls -la target/dist
