# TascaFono

Uno smartphone originale per Minecraft Java 1.21.11 (Fabric): fotocamera con la grafica vera del gioco, selfie, galleria, note, messaggi e chiamate vocali, anche tra server diversi.

## Il telefono (mod, su ogni computer)
Serve [Fabric API](https://modrinth.com/mod/fabric-api). **J** apre il telefono (si cambia in Opzioni > Comandi). Nella fotocamera: clic sinistro scatta, destro gira l'obiettivo, J esce. Foto, note e messaggi restano in `.minecraft/tascafono`.

## Il ponte (plugin, su un solo server Paper 1.21.11)
Fa parlare i telefoni e usa la porta del gioco. Metti `tascafono-ponte-*.jar` in `plugins` e riavvia. Poi, nel telefono: Rubrica > Imposta il ponte > indirizzo del server. Vale anche mentre giochi altrove. Senza server Minecraft: `java -jar tascafono-ponte-*.jar 25590`.

## Privacy
- La mod si collega solo al ponte che scegli tu, e a Mojang per dimostrare che l'account e' tuo.
- Voce e testi sono cifrati da telefono a telefono. Il ponte non li salva; vede pero' chi parla con chi e gli IP. Le chiavi le scambia il ponte, quindi usane uno di cui ti fidi.
- Ci si sente solo se ci si aggiunge a vicenda. Il microfono e' aperto solo durante una chiamata.
- I messaggi salvati sul computer non sono cifrati.
