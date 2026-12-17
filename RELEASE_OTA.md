# Guida Rilasci e Aggiornamenti OTA (In-App)

Questo documento descrive la procedura completa per compilare, firmare e distribuire gli aggiornamenti dell'app Android **Picking Cloud** tramite aggiornamento diretto in-app (OTA).

---

## 1. Come funziona l'aggiornamento OTA nell'app

- **Classe responsabile**: `app/src/main/java/cloud/picking/app/pickingcloud/helper/AppUpdater.java`
- **Endpoint remoto**: `https://picking.cloud/apk/version.json`
- **Punti di attivazione**:
  - **Automatico**: all'avvio di `MainActivity` (dopo la prima sincronizzazione, al massimo una volta ogni 30 minuti, solo se connesso).
  - **Manuale**:
    - Menu laterale → tocco su `Versione App X.Y`
    - `Impostazioni` → sezione **AGGIORNAMENTI** → **Verifica aggiornamenti**
- **Logica**:
  1. Scarica `https://picking.cloud/apk/version.json` (senza cache, gestendo redirect HTTP/HTTPS e CA bundle per Android 7.0+).
  2. Confronta `versionCode` remoto con `BuildConfig.VERSION_CODE` installato.
  3. Se `versionCode` remoto > installato, mostra il popup con changelog e pulsante **Aggiorna ora**.
  4. Se sul palmare ci sono dati non sincronizzati (ordini modificati, liste complete, ubicazioni temporanee), mostra un avviso nel popup con il pulsante **Sincronizza prima**.
  5. Su Android 8.0+ (API 26+), se il permesso `Consenti da questa origine` (`REQUEST_INSTALL_PACKAGES`) non è attivo, apre direttamente le impostazioni Android e riprende il download al rientro.
  6. Scarica l'APK nella cache dell'app (`updates/pickingcloud-update.apk`), verifica l'eventuale `sha256` e avvia l'installer di sistema tramite `FileProvider` (`${applicationId}.fileprovider`).
  7. Alla riapertura successiva ripulisce automaticamente gli APK residui dalla cache.

---

## 2. Procedura per pubblicare una nuova versione

### Step 1 — Aggiornare la versione
Apri `app/build.gradle` e incrementa:
- `versionCode` (intero sempre crescente, es. `10` → `11`)
- `versionName` (stringa visibile all'utente, es. `"1.7"` → `"1.8"`)

> **Nota**: controlla anche `version_name` in `app/src/main/java/cloud/picking/app/pickingcloud/helper/Api.java` se il backend usa il parametro di query `version_name`.

### Step 2 — Compilare APK release firmato e generare `version.json`
Dalla root del progetto (`app-android/`), esegui:

```bash
./build-release.sh --changelog "- Novità 1\n- Novità 2"
```

Opzioni disponibili:
- `--changelog "..."`: elenco novità mostrato nel popup sul palmare (usa `\n` per andare a capo).
- `--mandatory`: imposta `"mandatory": true` in `version.json` (impedisce di chiudere il popup senza aggiornare).

Lo script esegue automaticamente:
1. Compilazione `assembleRelease` firmata con il keystore di release.
2. Copia dell'APK firmato in:
   - `releases/pickingcloud-<versionName>.bin` *(per upload OTA sul server: l'hosting `www.picking.cloud` blocca il download diretto di `.apk` con `HTTP 403`, mentre `.bin` viene scaricato regolarmente e rinominato in locale dall'app in `pickingcloud-update.apk`)*;
   - `releases/pickingcloud-<versionName>.apk` *(identico al `.bin`, comodo per la prima installazione manuale/USB su nuovi terminali)*.
3. Calcolo automatico dell'hash `SHA-256`.
4. Generazione di `releases/version.json` con `apkUrl` già puntato al file `.bin`.

### Step 3 — Caricare i file sul server
Carica nella cartella pubblica `picking.cloud/apk/` entrambi i file generati in `releases/`:
1. `releases/pickingcloud-<versionName>.bin` → `https://picking.cloud/apk/pickingcloud-<versionName>.bin`
2. `releases/version.json` → `https://picking.cloud/apk/version.json`

> **Ordine consigliato**: carica **prima il `.bin`** e **poi `version.json`**, così nessun palmare potrà provare a scaricare un file non ancora presente sul server.

### Esempio di `version.json`
```json
{
  "versionCode": 11,
  "versionName": "1.8",
  "apkUrl": "https://picking.cloud/apk/pickingcloud-1.8.bin",
  "changelog": "- Descrizione novità 1\n- Descrizione novità 2",
  "mandatory": false,
  "sha256": "<sha256-calcolato-da-build-release.sh>"
}
```
- `apkUrl` può essere un URL completo oppure solo il nome file relativo (es. `"pickingcloud-1.8.bin"`), che viene risolto rispetto a `https://picking.cloud/apk/`.
- `sha256` è opzionale: se presente, l'app verifica l'integrità del file scaricato prima di lanciare l'installer.

---

## 3. Firma APK e Keystore di Release

- **Percorso keystore** (esterno al repo Git):
  `/Volumes/Archivio_Alberto/Lavoro/PickingCloud/keystore/pickingcloud-release.jks`
- **Configurazione locale** (ignorata da `.gitignore`):
  `app-android/keystore.properties` (contiene `storeFile`, `storePassword`, `keyAlias`, `keyPassword`).
- **Sicurezza**: **non committare mai** `.jks`, `.keystore` o `keystore.properties` su Git. Conservare un backup sicuro esterno del file `.jks` e delle relative credenziali.
- **Prima installazione sui terminali**:
  - Android consente l'aggiornamento "sopra" un'app esistente **solo se la firma coincide**.
  - Sui terminali che montano una vecchia build `v1.5` (vecchia chiave non più disponibile) o una build `debug`, è necessario disinstallare l'app **una sola volta** e installare `pickingcloud-<versionName>.apk` (release firmato).
  - Da quel momento in poi, tutti gli aggiornamenti futuri firmati con lo stesso keystore si installeranno direttamente in-app senza disinstallare e preservando sessione, impostazioni e dati locali.

---

## 4. Toolchain locale e comandi utili (macOS)

Il progetto usa Gradle 5.6.4 e JDK/Android SDK nella cartella locale `.android-toolchain`:

- **Build debug**:
  ```bash
  JAVA_HOME=/Volumes/Archivio_Alberto/Lavoro/PickingCloud/.android-toolchain/jdk/Contents/Home \
  GRADLE_USER_HOME=/Volumes/Archivio_Alberto/Lavoro/PickingCloud/.android-toolchain/gradle-home \
  /Volumes/Archivio_Alberto/Lavoro/PickingCloud/.android-toolchain/gradle/gradle-5.6.4/bin/gradle assembleDebug \
  -Pandroid.aapt2FromMavenOverride=/Volumes/Archivio_Alberto/Lavoro/PickingCloud/.android-toolchain/android-sdk/build-tools/34.0.0/aapt2
  ```
- **Installazione su terminale USB**:
  ```bash
  /Volumes/Archivio_Alberto/Lavoro/PickingCloud/.android-toolchain/android-sdk/platform-tools/adb devices
  /Volumes/Archivio_Alberto/Lavoro/PickingCloud/.android-toolchain/android-sdk/platform-tools/adb install -r releases/pickingcloud-1.7.apk
  ```
- **Verifica log dell'updater**:
  ```bash
  /Volumes/Archivio_Alberto/Lavoro/PickingCloud/.android-toolchain/android-sdk/platform-tools/adb logcat -d -s AppUpdater:E AppUpdater:D
  ```

---

## 5. Come testare un aggiornamento OTA su terminale USB

1. Installa sul terminale la build **release** corrente (es. `v1.7`, `versionCode 10`) disinstallando prima l'eventuale build `debug`.
2. Compila una versione di prova (o incrementa temporaneamente `versionCode` a `11` nel `version.json` sul server) e carica `.bin` + `version.json` su `picking.cloud/apk/`.
3. Apri l'app (o vai in **Impostazioni → Verifica aggiornamenti**):
   - verifica la comparsa del popup con changelog;
   - su Android 8+, verifica il flusso guidato per abilitare `Consenti da questa origine`;
   - conferma il download con barra di avanzamento e l'apertura automatica della schermata di installazione Android.
