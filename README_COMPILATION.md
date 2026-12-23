# Nocturne — Serveur FTP / FTPS / SFTP Android

Application Android (Kotlin / Jetpack Compose) qui transforme le téléphone en serveur de fichiers local :
**SFTP** (Apache MINA SSHD), **FTPS explicite** et **FTP** (Apache FtpServer), avec accès au stockage via le SAF (Storage Access Framework).

- Nom affiché : **Nocturne**
- Package : `com.droidserver.pro`
- Thème : sombre **ardoise douce** (anthracite lisible) avec accents **pastel** — menthe, bleu pervenche, pêche et rose poudré (Material 3)
- Icône : mosaïque de 136 petits cubes 3D en menthe pastel et bleu pastel sur fond anthracite
- Android 14+ minimum (`minSdk = 34`, `targetSdk = 35`)

## 1. Prérequis

- **Android Studio Ladybug (2024.2+)** ou supérieur
- **JDK 17** (inclus avec Android Studio)
- **Android SDK Platform 35**
- **Android SDK Build-Tools 35.0.0+**

## 2. Compilation Debug

Dans Android Studio :
1. Ouvrez le dossier du projet.
2. Laissez Gradle synchroniser les dépendances (`sshd-core`, `sshd-sftp`, `ftpserver-core`, `bcprov-jdk18on`, `bcpkix-jdk18on`, EdDSA, Hilt, Jetpack Compose).
3. Menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

En ligne de commande (Linux / macOS) :

```bash
./gradlew assembleDebug
```

Sur Windows PowerShell :

```powershell
.\gradlew.bat assembleDebug
```

L'APK généré se trouve à : `app/build/outputs/apk/debug/app-debug.apk`

```bash
cp app/build/outputs/apk/debug/app-debug.apk nocturne-<versionName>-debug.apk
adb install -r nocturne-<versionName>-debug.apk
```

## 2 bis. Versionnement

Toute modification de l'application incrémente la version **avant** la compilation :

- `versionCode` + 1 et patch de `versionName` + 1 (ex. `1.0.6` → `1.0.7`) dans `app/build.gradle.kts` ;
- script dédié : `python scripts/bump_version.py` (affiche la nouvelle version et le nom d'APK conseillé `nocturne-<versionName>-debug.apk`) ;
- l'APK est livré et déposé sous `nocturne-<versionName>-debug.apk` (l'ancien fichier de version est retiré du dossier de partage).

Version actuelle : **1.0.7** (`versionCode = 8`).

## 3. Compilation Release signée

### Étape A : Générer un keystore de signature
```bash
keytool -genkeypair -v \
  -keystore nocturne-release.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias nocturne
```

### Étape B : Compiler et signer
```bash
./gradlew assembleRelease

$ANDROID_HOME/build-tools/35.0.0/apksigner sign \
  --ks nocturne-release.jks \
  --ks-key-alias nocturne \
  --out nocturne-release.apk \
  app/build/outputs/apk/release/app-release-unsigned.apk

$ANDROID_HOME/build-tools/35.0.0/apksigner verify nocturne-release.apk
```

## 4. Tests unitaires et validation sur appareil réel

Exécuter la suite de tests JVM :

```bash
./gradlew testDebugUnitTest
```

### Tests terrain recommandés (WinSCP, FileZilla, OpenSSH)
1. **SFTP (OpenSSH)** :
   ```bash
   sftp -P 2222 android@<IP_LOCALE_TELEPHONE>
   ```
   Vérifier `ls`, `mkdir test`, `put fichier.bin`, `get fichier.bin`, `rename`, `rm`.
2. **SFTP (Clé publique)** :
   Coller la clé `~/.ssh/id_ed25519.pub` dans l'onglet **Sécurité** et se connecter sans mot de passe.
3. **FTPS (FileZilla)** :
   Protocole *FTP*, chiffrement *Exiger FTP explicite sur TLS* (ou *Implicite* si activé), port `2121`, accepter le certificat auto-signé généré par l'application.
4. **Arrière-plan Android 14+** :
   Passer l'application en arrière-plan, vérifier la notification persistante, lancer un transfert volumineux (> 500 Mo) et tester le bouton **Arrêter le serveur** depuis la notification.

## Notes techniques SFTP sur Android

Android ne définit ni `user.home`, ni `user.name`, ni `javax.management`. Avant tout chargement d'`org.apache.sshd.server.ServerBuilder`, `DroidServerApplication.configureAndroidSshEnvironment()` :
- définit `user.home`, `user.name`, `org.apache.sshd.currentUser`, `OsUtils.setAndroid(true)`, `OsUtils.setCurrentUser("android")` et `PathUtils.setUserHomeFolderResolver(...)` ;
- remplace le fournisseur BouncyCastle allégé d'Android par BouncyCastle complet + EdDSA ;
- fournit les stubs `javax.management.ReflectionException` / `MBeanException` référencés par `ExceptionUtils` de MINA SSHD ;
- pré-chauffe `ServerBuilder` pour faire remonter la cause réelle en cas d'échec.
