# Public release identity, read from the manifest. Sourced by build.sh and the workflow.
# Changing the signer breaks in-place updates, so its certificate is pinned here.
RELEASE_ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)
RELEASE_MANIFEST=$RELEASE_ROOT/app/src/main/AndroidManifest.xml
RELEASE_PACKAGE=$(sed -n 's/^[[:space:]]*package="\([^"]*\)".*/\1/p' "$RELEASE_MANIFEST")
RELEASE_VERSION=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$RELEASE_MANIFEST")
RELEASE_CODE=$(sed -n 's/.*android:versionCode="\([^"]*\)".*/\1/p' "$RELEASE_MANIFEST")
RELEASE_TAG=$RELEASE_CODE-$RELEASE_VERSION
RELEASE_APK=NotifDock-$RELEASE_VERSION.apk
# SHA-256 of the release signing certificate, 64 lowercase hex digits. The workflow does not release without it.
RELEASE_CERT_SHA256=1d653d542e51f65676022f8ae3729c36b7c4512589821cbe9639ed1edfbd8ba7

if [ "$RELEASE_PACKAGE" != io.github.dipsysu.notifdock ] ||
        ! [[ $RELEASE_CODE =~ ^[1-9][0-9]*$ ]] ||
        ! [[ $RELEASE_VERSION =~ ^[0-9]+\.[0-9]+\.[0-9]+([.-][A-Za-z0-9.-]+)?$ ]]; then
    echo "Invalid release identity in the manifest." >&2
    exit 1
fi
