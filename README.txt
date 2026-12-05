MONEY NOTIFY 1.1 (Fabric, Minecraft 1.21.11) - mod só de cliente, feito para o BawMC (/pay)

OPÇÃO A - COMPILAR SEM INSTALAR NADA (GitHub)
1) Crie um repositório no GitHub e envie TODO o conteúdo desta pasta (inclusive .github).
2) Aba "Actions" -> workflow "build" -> espere ficar verde.
3) Abra a execução -> "Artifacts" -> baixe "moneynotify-jar".
4) Use o .jar que NÃO termina em -sources. Coloque na pasta mods junto com o Fabric API.

OPÇÃO B - COMPILAR NO PC
JDK 21 + Gradle -> na pasta: gradle build  (o .jar sai em build/libs)

CALIBRAR NO BAWMC (1 minuto)
1) Entre no servidor e digite /moneynotify debug
2) Peça para um amigo te mandar um /pay (ou mande para ele).
3) A mensagem aparecerá no seu chat como [MoneyNotify debug] ... . Se o toast aparecer, pronto.
4) Se NÃO aparecer o toast, copie essa linha (ou do logs/latest.log) e ajuste
   receivePatterns / sendPatterns em config/moneynotify.json (/moneynotify reload recarrega).

COMANDOS
/moneynotify test receive 10m | /moneynotify test send 500 | /moneynotify debug | /moneynotify reload

TIERS: 10k=1, 100k=2, 1m=3, 10m=4 (config: tierThresholds)
