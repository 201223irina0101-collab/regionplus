DragonDonate 2.0 - как запустить
================================
Нужно только: Paper 1.20.x/1.21.x, Java 17+ и этот плагин.
LuckPerms и EssentialsX НЕ нужны: ранги, префиксы, дома, киты и все команды внутри плагина.
(Если EssentialsX всё же стоит - уберите его или отключите в его config.yml команды, которые есть у нас.)

1. Соберите jar на GitHub (вкладка Actions - Artifacts), положите в plugins/.
2. Запустите сервер, зайдите, дайте себе OP командой в консоли: op ВашНик
3. Выдача доната:  /grant Ник dragon   (ранги: villager, titan, knight, killer, magister, imperator, dragon;
   player - снять ранг). Сразу меняются: префикс в чате и табе, лимиты приватов, слотов аукциона,
   домов /sethome, доступные команды и киты.
4. Наполните киты: /kit edit dragon (положите предметы, закройте окно). Так для каждого ранга.
5. Лимиты и префиксы можно менять в plugins/DragonDonate/config.yml (потом перезапуск).

Что открывается с каждым рангом (каждый включает предыдущие)
  Villager  - /kit villager
  TITAN     - /kit titan, /feed
  Knight    - /kit knight, /ignore, /clear
  Killer    - /kit killer, /repair, /near, /time
  MAGISTER  - /kit magister, /nick, /repair all, /heal, /tptoggle, пропуск квестов
  IMPERATOR - /kit imperator, /lightning, /setwarp
  DRAGON    - /kit dragon, /fly, /grant
Админ (OP) имеет всё и считается DRAGON.

Команды всех игроков
  /rank (ваш ранг и лимиты)  /sethome /home /delhome /homes
  /rgg  /rg claim|delete|list|info|addmember|removemember
  /ah  /ah sell <цена>   /trade <ник>|accept|deny
  /casino  /bet <сумма>   /killer <сумма> <ник>  /killer list
  /balance /pay /baltop /sell hand|all /prices
  /warp /warps /spawn /tpa /tpaccept /tpdeny /quests /kit
Админ: /quest ... /kit edit <имя> /setwarp(IMPERATOR+) /delwarp /setspawn /vanish /gm /invsee /bc
       /eco /setprice /pvpwand /pvpzone /setnpc /delnpc /gologram
