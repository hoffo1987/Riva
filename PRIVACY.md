# Privacy

[English](#english) · [Italiano](#italiano)

## English

Valid for Riva 3.2.0. If a later version changes something written here, this page changes with it.

**In short.** Riva has no server, no account, no advertising, no analytics and no crash reports. The people who make it receive nothing from your phone. Your phone contacts the site of the post you asked for, and nobody else unless you say so.

### What stays on your phone

- **The files you save**, in `Download/Riva`. They are ordinary files: your gallery and any app you allow can see them, and they stay there if you remove Riva. If you choose a folder for each author, the name of the author becomes the name of a folder, which those apps can see too.
- **A small database**, `riva.db`: the download queue, the last 200 finished or failed requests with link, author and caption, until you remove them, and, for each saved file, the address of the post, the site, the author, the caption, the position in the post and whether its sound may be saved on its own. The archive uses it for searching and for telling you that you already have a post.
- **A copy of the archive**, only if you save one. It is a readable file with sites, authors, captions, links and favorites, and it stays where you put it. It has no photos, videos, cookies or temporary addresses. When you restore one, the posts that are not on this phone are kept in the storage of the app, so that you can save them again.
- **Your settings**, such as theme, vibration, the choices about downloads and links and, if you write them, your name and usernames. When you open a site from Home, that site sees the username you gave for it.
- **A newer yt-dlp**, only if you asked for the update.
- **Temporary files** while a download is checked. They are removed when it ends.
- **Page data and cookies of the built-in browser**, only if you open it. If you sign in to a site there, its cookies hold that sign-in.

Riva does not write addresses, clipboard text or cookies to the system log.

### What goes to the sites

Nothing leaves the phone until you share a link to Riva or tap to save one. Then the phone opens the post on its own site and downloads the files from the servers that site uses. Like any web server, they can see your IP address, the address of the post, the time and the name and version of the app, which Riva states openly.

- Riva does not send a phone identifier or your location. It reads the posts you share without an account. The exceptions are an Instagram story, explained below, and what you save with a tap in the built-in browser.
- For one TikTok post, the anonymous cookies that TikTok sets are kept in memory and sent back only to TikTok, then thrown away.
- When you pick from a carousel, the small previews are downloaded from the same site.
- After a restart of the phone Riva starts only if a download was waiting, and goes on with that one.
- The built-in browser is different: there a site sees what it would see in any browser, and its own rules apply. Riva blocks third-party cookies in it. Riva uses its cookies outside the browser in two cases only: your Instagram sign-in for a story you share, as explained below, and the anonymous token `tt_chain_token` of TikTok, without which the files of a TikTok page you save there do not open. That one goes back only to TikTok. When you tap to save there and Riva cannot get the item without an account, it asks Instagram for that one item from inside the page, with the sign-in you have there. The pages are drawn by the WebView of Android, which can check dangerous addresses with Google Safe Browsing.
- yt-dlp works on the phone. It is not an online service.

Three other addresses are contacted only if you ask. The update of yt-dlp in the settings downloads it from PyPI, the public Python package index. The version of Riva in the settings, when you tap it, asks GitHub which one is the latest. Both see your IP address. Links in the settings open in your browser.

### Your Instagram sign-in and stories

Instagram shows stories only to signed-in people. If you never sign in inside Riva, nothing here applies to you.

- When you share an Instagram story, Riva first asks for it without an account. It opens the page of the story and the public page of the profile.
- If Instagram refuses, the profile is public, you have signed in to Instagram in the built-in browser and you have said yes, Riva asks again with that sign-in. It asks for your yes before the first time, and again whenever you turn the switch back on in Settings. For Instagram this request comes from your account, like a visit in a browser. Riva presents it as a computer browser, not by its own name, because the story pages known to work are the ones Instagram gives to those.
- It is usually one request, and at most three each time you share a story or try again. The page of one story already lists the others that profile has online, and Riva shows them so that you can choose. When Riva finds the story in another way, one of the three requests asks for that list. Riva downloads their small previews from Instagram's file servers, without your sign-in, and the files only of those you choose. If Instagram asks to wait or wants a check, Riva stops and does not use the sign-in for 15 minutes. It keeps the time when that ends with the settings.
- Riva sends the three cookies that make the sign-in, and only to `https://www.instagram.com`. They never go to the servers that hold the photos and videos, to the people who make Riva or to anyone else. Riva does not copy them elsewhere, does not change them and never sees your password, which you type in the page of Instagram.
- Riva does not save by itself stories of private profiles, or stories that Instagram marks for close friends or subscribers. When the public page does not say whether a profile is private, Riva asks with the sign-in and saves the story only if the answer says that it is not. You can open the others in the built-in browser and save the one on screen with a tap.
- You can turn this off in the settings, or remove the sign-in with the button that clears the browser's cookies.

Instagram does not like automatic tools. Heavy use can bring it to ask for a check or to limit your account.

### Clipboard

Android can tell an app that the clipboard holds a link without handing over the text. Riva uses only that to offer a copied link when you open it, from Android 12 on. It reads the text when you tap to save or paste it, uses it if it is a supported link, and does not store or send anything else. You can turn the offer off in the settings. The quick settings tile and the shortcut to paste only open a sheet: the text is read when you tap its button.

### Notifications

They are optional and made on the phone. There is no push service. Without them the downloads work the same.

### Backup and new phone

Riva is left out of cloud backups. If you move to a new phone with Android's direct transfer, only the settings go across. The database, your favorites, page data, cookies and temporary files never do. Copy the files in `Download/Riva` as you do with your other files, and save a copy of the archive in the settings to bring authors, captions and favorites with you.

### How to delete

- One or more files: delete them in the archive, or with any file app.
- The browser's cookies and page data, your sign-ins included: use the button in the settings.
- Everything Riva knows: Android settings, Apps, Riva, Storage, Clear storage. Or remove the app.
- The saved files remain in `Download/Riva` until you delete them.

There is nothing to ask us to delete, because we have nothing.

### Outside the app

If you download Riva from GitHub or a store, or write to us there, the privacy policy of that service applies.

### Questions

Open an [issue on GitHub](https://github.com/hoffo1987/Riva/issues). It is public, so leave out personal details. For a security problem follow [SECURITY.md](SECURITY.md).

## Italiano

Vale per Riva 3.2.0. Se una versione successiva cambia qualcosa di ciò che è scritto qui, cambia anche questa pagina.

**In breve.** Riva non ha server, account, pubblicità, statistiche o segnalazioni automatiche degli errori. Chi la sviluppa non riceve nulla dal tuo telefono. Il telefono contatta il sito del post che hai chiesto, e nessun altro se non lo decidi tu.

### Cosa resta sul telefono

- **I file che salvi**, in `Download/Riva`. Sono file normali: li vedono la galleria e le app a cui lo permetti, e restano lì anche se togli Riva. Se scegli una cartella per ogni autore, il nome dell'autore diventa il nome di una cartella, che quelle app vedono.
- **Un piccolo database**, `riva.db`: la coda dei download, le ultime 200 richieste finite o non riuscite con link, autore e didascalia, finché non le togli, e, per ogni file salvato, l'indirizzo del post, il sito, l'autore, la didascalia, la posizione nel post e se il suo audio si può salvare da solo. L'archivio lo usa per cercare e per dirti che hai già un post.
- **Una copia dell'archivio**, solo se la salvi tu. È un file leggibile con siti, autori, didascalie, link e preferiti, e resta dove lo metti. Non contiene foto, video, cookie o indirizzi temporanei. Quando ne ripristini una, i post che non sono su questo telefono restano nella memoria dell'app, così puoi salvarli di nuovo.
- **Le tue preferenze**, come il tema, la vibrazione, le scelte su download e link e, se li scrivi, il tuo nome e i tuoi nomi utente. Quando apri un sito dall'Inizio, quel sito vede il nome utente che hai indicato per lui.
- **Una versione più nuova di yt-dlp**, solo se hai chiesto l'aggiornamento.
- **File temporanei** mentre un download viene controllato. Vengono tolti quando finisce.
- **Dati delle pagine e cookie del browser integrato**, solo se lo apri. Se lì accedi a un sito, i suoi cookie contengono quell'accesso.

Riva non scrive indirizzi, testo degli appunti o cookie nel registro di sistema.

### Cosa arriva ai siti

Dal telefono non parte nulla finché non condividi un link con Riva o tocchi per salvarlo. A quel punto il telefono apre il post sul suo sito e scarica i file dai server che quel sito usa. Come ogni server web, possono vedere il tuo indirizzo IP, l'indirizzo del post, l'ora e il nome e la versione dell'app, che Riva dichiara apertamente.

- Riva non invia identificativi del telefono o la tua posizione. Legge senza account i post che condividi. Le eccezioni sono una storia di Instagram, spiegata più sotto, e quello che salvi con un tocco nel browser integrato.
- Per un singolo post di TikTok, i cookie anonimi impostati da TikTok restano in memoria, tornano solo a TikTok e poi vengono buttati.
- Quando scegli in un carosello, le piccole anteprime vengono scaricate dallo stesso sito.
- Dopo un riavvio del telefono Riva parte solo se un download era in attesa, e continua con quello.
- Il browser integrato è un'altra cosa: lì un sito vede quello che vedrebbe in qualsiasi browser, e valgono le sue regole. Riva vi blocca i cookie di terze parti. Usa i suoi cookie fuori dal browser in due soli casi: il tuo accesso a Instagram per una storia che condividi, come spiegato più sotto, e il codice anonimo `tt_chain_token` di TikTok, senza il quale i file di una pagina di TikTok che salvi da lì non si aprono. Quello torna solo a TikTok. Quando tocchi per salvare e Riva non riesce ad avere il contenuto senza account, lo chiede a Instagram da dentro la pagina, solo quello, con l'accesso che hai fatto lì. Le pagine sono disegnate dalla WebView di Android, che può controllare gli indirizzi pericolosi con Google Safe Browsing.
- yt-dlp lavora sul telefono. Non è un servizio online.

Altri tre indirizzi vengono contattati solo se lo chiedi. L'aggiornamento di yt-dlp nelle preferenze lo scarica da PyPI, l'indice pubblico dei pacchetti Python. La versione di Riva nelle preferenze, quando la tocchi, chiede a GitHub qual è l'ultima. Entrambi vedono il tuo indirizzo IP. I link nelle preferenze si aprono nel tuo browser.

### Il tuo accesso a Instagram e le storie

Instagram mostra le storie solo a chi ha fatto l'accesso. Se non accedi mai dentro Riva, questa parte non ti riguarda.

- Quando condividi una storia di Instagram, Riva prima la chiede senza account. Apre la pagina della storia e la pagina pubblica del profilo.
- Se Instagram rifiuta, il profilo è pubblico, hai fatto l'accesso a Instagram nel browser integrato e hai detto di sì, Riva la chiede di nuovo con quell'accesso. Il tuo sì lo chiede prima della prima storia, e di nuovo ogni volta che riaccendi l'interruttore in Preferenze. Per Instagram questa richiesta arriva dal tuo account, come una visita in un browser. Riva la presenta come un browser da computer, non con il proprio nome, perché le pagine delle storie che si sa funzionare sono quelle che Instagram dà a quei browser.
- Di solito è una richiesta sola, e al massimo tre ogni volta che condividi una storia o riprovi. La pagina di una storia elenca già le altre che quel profilo ha online, e Riva te le mostra per farti scegliere. Quando trova la storia in un altro modo, una delle tre richieste chiede quell'elenco. Riva scarica le loro piccole anteprime dai server dei file di Instagram, senza il tuo accesso, e i file solo di quelle che scegli. Se Instagram chiede di aspettare o vuole una verifica, Riva si ferma e non usa l'accesso per 15 minuti. L'ora in cui finisce la pausa resta tra le preferenze.
- Riva invia i tre cookie che formano l'accesso, e solo a `https://www.instagram.com`. Non vanno mai ai server che contengono foto e video, a chi sviluppa Riva o a qualcun altro. Riva non li copia altrove, non li modifica e non vede mai la tua password, che scrivi nella pagina di Instagram.
- Riva non salva da sola le storie dei profili privati, o quelle che Instagram segna per gli amici più stretti o per gli abbonati. Quando la pagina pubblica non dice se un profilo è privato, Riva chiede la storia con l'accesso e la salva solo se la risposta dice che non lo è. Le altre puoi aprirle nel browser integrato e salvare con un tocco quella sullo schermo.
- Puoi disattivare tutto questo nelle preferenze, o togliere l'accesso con il pulsante che cancella i cookie del browser.

A Instagram non piacciono gli strumenti automatici. Un uso intenso può portarlo a chiedere una verifica o a limitare il tuo account.

### Appunti

Android può dire a un'app che negli appunti c'è un link senza consegnarle il testo. Riva usa solo questo per proporti un link copiato quando la apri, da Android 12 in poi. Legge il testo quando tocchi per salvarlo o incollarlo, lo usa se è un link supportato, e non conserva né invia altro. Puoi disattivare la proposta nelle preferenze. Il riquadro delle impostazioni rapide e la scorciatoia per incollare aprono solo un pannello: il testo viene letto quando tocchi il suo pulsante.

### Notifiche

Sono facoltative e nascono sul telefono. Non c'è un servizio push. Senza notifiche i download funzionano allo stesso modo.

### Backup e telefono nuovo

Riva resta fuori dai backup nel cloud. Se passi a un telefono nuovo con il trasferimento diretto di Android, passano solo le preferenze. Il database, i preferiti, i dati delle pagine, i cookie e i file temporanei non passano mai. Copia i file di `Download/Riva` come fai con gli altri, e salva una copia dell'archivio dalle preferenze per portare con te autori, didascalie e preferiti.

### Come eliminare

- Uno o più file: eliminali nell'archivio, o con qualsiasi app per i file.
- Cookie e dati delle pagine del browser, accessi compresi: usa il pulsante nelle preferenze.
- Tutto quello che Riva sa: Impostazioni di Android, App, Riva, Spazio di archiviazione, Cancella dati. Oppure togli l'app.
- I file salvati restano in `Download/Riva` finché non li elimini.

Non c'è nulla da chiederci di cancellare, perché non abbiamo nulla.

### Fuori dall'app

Se scarichi Riva da GitHub o da uno store, o ci scrivi lì, vale l'informativa di quel servizio.

### Domande

Apri una [segnalazione su GitHub](https://github.com/hoffo1987/Riva/issues). È pubblica, quindi non mettere dati personali. Per un problema di sicurezza segui [SECURITY.md](SECURITY.md).
