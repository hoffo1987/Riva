# Riva

Riva è un'app Android che salva le foto e i video dei post pubblici. Condividi un post da qualsiasi app e i file arrivano in `Download/Riva` sul telefono. Riva non ha account propri, pubblicità, tracker e nemmeno un nostro server in mezzo: il telefono parla con il sito del post.

[Read in English](../README.md) · [Privacy](../PRIVACY.md) · [Novità](../CHANGELOG.md) · [Versioni](https://github.com/hoffo1987/Riva/releases)

| Inizio | Archivio | Condivisione | Visualizzatore | Tema scuro |
| --- | --- | --- | --- | --- |
| <img src="../fastlane/metadata/android/it-IT/images/phoneScreenshots/1_home.jpg" width="160" alt="Inizio, con la baia e il campo per un link"> | <img src="../fastlane/metadata/android/it-IT/images/phoneScreenshots/2_archive.jpg" width="160" alt="Archivio di foto e video salvati"> | <img src="../fastlane/metadata/android/it-IT/images/phoneScreenshots/3_share.jpg" width="160" alt="Riva aperta sopra l'app da cui è stato condiviso un post"> | <img src="../fastlane/metadata/android/it-IT/images/phoneScreenshots/4_viewer.jpg" width="160" alt="Una foto salvata nel visualizzatore"> | <img src="../fastlane/metadata/android/it-IT/images/phoneScreenshots/5_dark.jpg" width="160" alt="Inizio con il tema scuro"> |

Riva è un progetto indipendente. Non è affiliata a Instagram, TikTok o agli altri siti nominati qui, che non la approvano e non la sostengono. I nomi servono solo a dire quali link legge.

## Cosa fa

- **Salva con Condividi.** Tocca Condividi su un post e scegli Riva. Il download parte e tu resti nell'app da cui venivi. Puoi anche incollare un link, o un testo con più link: vanno tutti in coda.
- **Ti fa scegliere nei caroselli.** Prendi le foto e i video che vuoi. Il nome di ogni file conserva la posizione originale nel post, anche se ne prendi solo alcuni.
- **Ti mostra tutte le storie di un profilo.** Condividi una storia e Riva ti fa vedere tutto quello che quel profilo ha online, con la storia condivisa già scelta.
- **Continua in background.** Puoi uscire dall'app o spegnere lo schermo. La coda riparte da sola quando torna la connessione e dopo un riavvio del telefono. Se un sito chiede di rallentare, Riva aspetta e riprova. La notifica è facoltativa.
- **Prende la migliore versione pubblica.** Riva confronta le versioni che un sito offre a tutti, legge dove può le dimensioni, i fotogrammi al secondo e il bitrate reali, e conserva i byte originali. Non ha un proprio limite di risoluzione, non ingrandisce e non ricomprime. Se preferisci video più piccoli, scegli 1080p o 720p nelle preferenze.
- **Tiene solo l'audio.** Da un video salvato, Riva scrive lo stesso audio in un file `.m4a`. Dove un sito presta musica ai post, solo quando dice che il suono è dell'autore.
- **Ti fa ritrovare le cose.** L'archivio cerca per autore, didascalia, nome e sito, apre i file a schermo intero, li condivide e li elimina. Mostra quanto spazio occupa ogni sito e quali sono i file più grandi.
- **Non ti fa perdere l'archivio.** Salva una copia di autori, didascalie, link e preferiti in un file leggibile, e la ripristina su un altro telefono.
- **Come vuoi tu.** Solo con il Wi-Fi, una cartella per ogni autore, un riquadro nelle impostazioni rapide e le scorciatoie sull'icona.
- **Importa i tuoi file.** Condividi una foto o un video con Riva per tenerne una copia identica nello stesso archivio.
- **Italiano e inglese**, tema chiaro e scuro, TalkBack, testo grande e movimento ridotto.

## Dove funziona

Riva legge con il proprio codice i post pubblici di Instagram e TikTok: foto, video, reel e caroselli. Legge anche i post pubblici dei siti qui sotto, sul telefono, in parte con [yt-dlp](https://github.com/yt-dlp/yt-dlp) e in parte con il proprio codice.

Facebook, X, Threads, Pinterest, Bluesky, Twitch, Imgur, LinkedIn, Tumblr, Dailymotion, Snapchat, Mastodon

Da Facebook solo video e reel, da Twitch solo clip, da Snapchat solo Spotlight. Mastodon ha migliaia di server: Riva legge mastodon.social, mstdn.social, mas.to, mastodon.uno, sociale.network, techhub.social e mstdn.jp.

YouTube è escluso per scelta, e resterà escluso.

## Cosa aspettarsi

- Riva legge i post che chiunque può aprire senza accesso. Non chiede mai una password e non aggira account privati, limiti di richieste o flussi protetti.
- I siti cambiano senza avvisare. Un tipo di link che oggi funziona può smettere, finché non si aggiorna Riva o yt-dlp. Puoi aggiornare yt-dlp, che legge X, Pinterest, Bluesky, Twitch, Imgur e Dailymotion, dalle preferenze, solo quando lo chiedi tu. Per gli altri siti la correzione arriva con una nuova versione di Riva.
- La migliore versione pubblica non è sempre il file caricato dall'autore. Alcuni siti mostrano meno a chi non ha fatto l'accesso.
- Quando un sito indica che la musica viene dal suo catalogo, Riva la lascia fuori. Se il sito offre una traccia video separata, salva quella e aggiunge `_senza_audio` al nome. Altrimenti dice perché si è fermata.
- Instagram mostra le storie solo a chi ha fatto l'accesso, quindi nessuna app può leggerle senza un account. Accedi una volta nel browser di Riva, di' di sì quando te lo chiede, e condividi la storia di un profilo pubblico: Riva ti mostra tutto quello che quel profilo ha online, con la storia condivisa già scelta, e aggiungi le altre che vuoi. Le altre storie che hai sullo schermo si salvano dal browser, con un tocco. L'accesso resta sul telefono e va solo a Instagram.
- Riva ha un piccolo browser per le pagine che non sa leggere da sola. Si apre solo se lo scegli tu. Lì puoi salvare, con un tocco, quello che il tuo account ti mostra, e quello che fai resta tra te e il sito.

Salva solo ciò che è tuo o che puoi tenere. Le condizioni di un sito o i diritti di un autore possono vietare una copia anche se il post è pubblico.

## Installazione

Serve Android 10 o successivo, su un dispositivo a 64 bit. Scarica l'APK dalle [versioni pubblicate](https://github.com/hoffo1987/Riva/releases):

| File | Per |
| --- | --- |
| `Riva-3.1.0-arm64-v8a.apk` | quasi tutti i telefoni e i tablet |
| `Riva-3.1.0-x86_64.apk` | emulatori e dispositivi con processore Intel o AMD |
| `Riva-3.1.0-universal.apk` | entrambi, se non sai quale scegliere. È più grande |

La prima volta Android chiede il permesso di installare app dal browser o dal gestore dei file. Per sapere quando esce una versione, aggiungi `https://github.com/hoffo1987/Riva` a [Obtainium](https://github.com/ImranR98/Obtainium): Riva non cerca da sola i propri aggiornamenti, a meno che tu non tocchi la versione nelle preferenze, sotto Aiuto.

Una versione nuova si installa sopra la vecchia e conserva le preferenze. Con ogni versione successiva puoi passare da uno dei tre file a un altro.

### Controllare il file

Tutte le versioni sono firmate con la stessa chiave. L'impronta SHA-256 del certificato è:

```
f4adcd07f6ff4462336bc7396aa36a0450daeba85ea4e7a9cb86247e7b7696a0
```

Con gli Android SDK Build Tools:

```
apksigner verify --print-certs Riva-3.1.0-arm64-v8a.apk
```

`SHA256SUMS`, accanto agli APK, contiene l'impronta di ciascuno. Su Linux e macOS usa `sha256sum --check --ignore-missing SHA256SUMS`, su Windows `Get-FileHash Riva-3.1.0-arm64-v8a.apk`.

## Permessi

Riva non chiede la galleria, i contatti, la posizione, il microfono o la fotocamera. Android ti chiede solo delle notifiche.

| Permesso | Perché |
| --- | --- |
| Internet (`INTERNET`) | per leggere il post e scaricare i file |
| Stato della rete (`ACCESS_NETWORK_STATE`) | per aspettare la connessione e riprendere quando torna |
| Notifiche (`POST_NOTIFICATIONS`) | per mostrare l'avanzamento e dirti quando un download finisce. Puoi dire di no, i download funzionano lo stesso |
| Attività avviate da te (`RUN_USER_INITIATED_JOBS`) | per finire un download che hai avviato anche se esci dall'app, da Android 14 in poi |
| Servizio in primo piano (`FOREGROUND_SERVICE`) | la stessa cosa, da Android 10 a 13 |
| Avvio insieme al telefono (`RECEIVE_BOOT_COMPLETED`) | per finire una coda interrotta da un riavvio. È spento quando non c'è niente in attesa |
| Tenere attivo il telefono (`WAKE_LOCK`) | perché non si addormenti a metà di un file |

Nel pacchetto compare anche `io.github.hoffo1987.riva.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`: la aggiunge una libreria perché le altre app non possano mandare messaggi a Riva. Non dà accesso a niente.

Cosa resta sul telefono e cosa arriva a ciascun sito è scritto in [PRIVACY.md](../PRIVACY.md).

## Compilazione

Servono JDK 17 o 21, l'SDK Android con la piattaforma 36 e i Build Tools 36.0.0, e Python 3.12. Imposta `JAVA_HOME` e `ANDROID_HOME`. Se `python` non è la 3.12, indica quella giusta in `RIVA_PYTHON`. La prima compilazione scarica Gradle, le librerie e yt-dlp, con versione e impronta fissate in `app/src/main/requirements.txt`.

```
./gradlew :app:assembleDebug
```

L'APK è `app/build/outputs/apk/debug/app-debug.apk`. Ha una firma di prova, quindi non può aggiornare una copia pubblicata. Aggiungi `-PrivaAbi=arm64-v8a` o `-PrivaAbi=x86_64` per un solo processore. Su Windows `.\build.ps1` compila e controlla anche il pacchetto. Con la chiave di firma nell'ambiente prepara i file da pubblicare.

## Test

```
pwsh tests/run.ps1 -JsonJar percorso/json-20250517.jar
```

Esegue sul computer i test Java, JavaScript e Python, senza telefono e senza rete. Serve anche Node.js. Su Windows funziona anche `powershell -File tests\run.ps1`, senza PowerShell 7. Il [jar di org.json](https://repo1.maven.org/maven2/org/json/json/20250517/json-20250517.jar) serve solo a questi test: se manca, quelli che leggono JSON vengono saltati.

[CONTRIBUTING.md](../CONTRIBUTING.md) spiega com'è organizzato il codice e cosa serve per una modifica. Per un problema di sicurezza vedi [SECURITY.md](../SECURITY.md). La guida per chi pubblica le versioni è in [RELEASE.md](RELEASE.md).

## Licenza

Riva è software libero, con la [GNU General Public License](../LICENSE) versione 3 o successiva. `SPDX-License-Identifier: GPL-3.0-or-later`

Contiene Python, yt-dlp, Chaquopy, AndroidX Media3 e altro software libero. L'elenco è in [NOTICE](../NOTICE), e i testi sono anche dentro l'app. [Hazel](https://github.com/SibtainOcn/Hazel) è stato un riferimento per l'organizzazione delle funzioni. Riva non contiene il suo codice.

Riva è scritta con strumenti di intelligenza artificiale, sotto la direzione di chi la mantiene.
