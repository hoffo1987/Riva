# Pubblicare una versione di Riva

Guida per chi firma e pubblica le versioni. Le regole esterne sono state rilette sulle pagine ufficiali il 30 dicembre 2026 e cambiano spesso: prima di un passo importante riapri il link.

## 1. Da preparare una volta sola

### La chiave di firma

La chiave è l'unica cosa che non si può rifare. Senza, nessuno potrà aggiornare Riva e [non potrai registrare l'app](https://developer.android.com/developer-verification/guides/faq).

- Tieni due copie cifrate in due posti diversi, uno fuori casa, e prova ad aprirne una.
- Conserva le password separate dal file.
- Non metterla mai in Git, in una chat, in un'email o tra i segreti di GitHub.
- L'impronta del certificato è pubblica e si può scrivere ovunque: `f4adcd07f6ff4462336bc7396aa36a0450daeba85ea4e7a9cb86247e7b7696a0`.

### Il progetto su GitHub

Le prime tre voci si possono attivare solo quando il progetto è pubblico.

1. In Settings, Advanced Security, attiva **Private vulnerability reporting**: `SECURITY.md` manda lì.
2. In Settings, Actions, scegli l'approvazione per le esecuzioni dei collaboratori esterni e lascia i permessi del token in sola lettura.
3. In Settings, Rules, proteggi `main`: niente push forzati e controllo CI obbligatorio.
4. In Settings, General, Releases, attiva le [release immutabili](https://docs.github.com/en/code-security/concepts/supply-chain-security/immutable-releases): dopo la pubblicazione nessuno può cambiare i file o il tag.

### La verifica degli sviluppatori Android

È il passo con una scadenza. [Google la estende a tutto il mondo dal gennaio 2027](https://developer.android.com/blog/posts/android-developer-verification-2027): prima con sette store, poi in alcuni mesi a tutti i Paesi e a tutte le fonti di installazione. [Gli altri store devono essere pronti entro il 1 marzo 2027](https://developer.android.com/developer-verification/guides/distributor-resources).

| Strada | Costo | Documento | Cosa vede chi installa |
| --- | --- | --- | --- |
| [Account completo](https://developer.android.com/developer-verification/guides) | 25 dollari, una volta | sì | niente di diverso da oggi |
| [Distribuzione limitata](https://developer.android.com/developer-verification/guides/limited-distribution) | gratis | no | solo 50 dispositivi autorizzati uno a uno |
| Nessuna registrazione | gratis | no | deve attivare la procedura avanzata, con un'attesa di 24 ore |

Per un'app pubblica serve l'account completo. Se pensi anche a Google Play, crea quello di Play Console: [vale pure per le app distribuite fuori](https://developer.android.com/developer-verification/guides/faq) e paghi una volta sola.

Passi, dalla [guida per i progetti open source](https://developer.android.com/developer-verification/guides/open-source-app-registration):

1. Crea l'account e verifica l'identità con il documento.
2. **Register package name**, scrivi `io.github.hoffo1987.riva`.
3. **Add key**, scrivi l'impronta qui sopra. Se la console chiede di provare che la chiave è tua, segue la firma di un APK di prova: fallo sul tuo computer.
4. Se uno store firma Riva con una chiave sua, come F-Droid senza build riproducibile, aggiungi anche quella.

Quando la registrazione è attiva scrivilo nel README, nella sezione Install.

## 2. Ogni versione

### I numeri

In `gradle.properties` aumenta `rivaVersionCode` di uno e scrivi la nuova `rivaVersionName`. `app/build.gradle` moltiplica il codice per dieci e aggiunge il processore:

| File | Versione 13 | Versione 14 |
| --- | --- | --- |
| universal | 130 | 140 |
| arm64-v8a | 131 | 141 |
| x86_64 | 132 | 142 |

Così ogni file di una versione nuova aggiorna qualsiasi file di una vecchia. Non cambiare questo schema dopo la prima uscita, e non diminuire mai il numero.

Aggiorna anche:

- `CHANGELOG.md`
- i nomi dei file nei due README
- `fastlane/metadata/android/*/changelogs/` con i tre file dei nuovi codici, 500 caratteri al massimo
- `app/src/main/assets/licenses/index.json`, se hai cambiato una libreria
- `AGENT` in `PublicPost.java`, il nome e la versione che Riva dichiara ai siti
- la versione di yt-dlp e la sua impronta in `app/src/main/requirements.txt`, quando serve, e lo stesso numero in `Core.java`

Il carattere di peso 600 non esiste nel pacchetto di DM Sans: `tools/make_font.py` lo ricava dai tagli 400 e 700, e in cima dice dove trovarli. Se cambi versione di DM Sans rifallo.

`tests/run.ps1` segnala quasi tutte le dimenticanze.

### La compilazione

1. Aspetta che il controllo CI su `main` sia verde.
2. Crea il tag: `git tag -a v3.2.0 -m "Riva 3.2.0"`, poi `git push origin v3.2.0`. Se hai una chiave per firmare i commit usa `-s` al posto di `-a`.
3. Clona da capo in una cartella nuova, al tag. Nell'APK entra il codice del commit, e chi vuole ricostruirlo parte da lì. Una cartella di lavoro collegata con `git worktree` non basta: Gradle non ci trova il commit.

   ```
   git clone --branch v3.2.0 https://github.com/hoffo1987/Riva.git riva-3.2.0
   ```

4. Imposta nella stessa finestra di PowerShell `RIVA_KEYSTORE`, `RIVA_STORE_PASS`, `RIVA_KEY_ALIAS` e, se serve, `RIVA_KEY_PASS`. Non salvarle in un file del progetto.
5. Esegui `.\build.ps1`. Compila tre volte e controlla pacchetto, codice di versione, processori, firma e allineamento a 16 KB. In `build` trovi i tre APK e `SHA256SUMS`.
6. Chiudi la finestra, così le password spariscono.

### Le prove sul telefono

- Installa `Riva-X-arm64-v8a.apk` **sopra** la versione precedente: `adb install -r`. Se Android rifiuta, la firma o il numero sono sbagliati. Non disinstallare per farlo passare.
- Controlla che ci siano ancora archivio e preferenze.
- Prova una foto, un video, un carosello, un sito letto da yt-dlp, la modalità aereo a metà download e il riavvio. La release passa da R8 e la versione di debug no: vanno provate tutte e due.
- Conserva una copia degli APK pubblicati.

### La pubblicazione

1. Su GitHub crea una Release dal tag, con il testo del changelog.
2. Allega i tre APK e `SHA256SUMS`. I nomi devono restare uguali da una versione all'altra, perché Obtainium li riconosce.
3. Scarica i file dalla pagina pubblica, controlla le impronte e installane uno.

Costo: zero.

### Perché la firma non è automatica

GitHub Actions compila e prova, ma non ha la chiave. Per firmare lì dovresti caricare chiave e password come segreti, e chi entrasse nel tuo account o in una delle azioni usate potrebbe firmare un'app al posto tuo. Per un progetto con una sola persona conviene firmare sul proprio computer.

Se un giorno vorrai automatizzare, usa un ambiente protetto con la tua approvazione obbligatoria. Questo è lo schema, da completare e provare prima di usarlo:

```yaml
on:
  push:
    tags: ['v*']
permissions:
  contents: write
jobs:
  release:
    runs-on: ubuntu-24.04
    environment: release   # con te come revisore obbligatorio
    steps:
      # Gli stessi passi di ci.yml, poi per ogni valore di rivaAbi:
      #   echo "$KEYSTORE_BASE64" | base64 -d > "$RUNNER_TEMP/riva.keystore"
      #   RIVA_KEYSTORE="$RUNNER_TEMP/riva.keystore" ./gradlew :app:assembleRelease -PrivaAbi=arm64-v8a
      #   gh release create "$GITHUB_REF_NAME" --draft --verify-tag *.apk SHA256SUMS
```
