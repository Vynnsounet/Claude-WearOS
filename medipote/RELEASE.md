# Publier MédiPote

## Construire la release

```bash
./gradlew :medipote:testDebugUnitTest :medipote:lintRelease   # vérifications
./gradlew :medipote:assembleRelease    # APK signé : medipote/build/outputs/apk/release/medipote-release.apk
./gradlew :medipote:bundleRelease      # AAB pour le Play Store : medipote/build/outputs/bundle/release/medipote-release.aab
```

Avant chaque nouvelle version, tester l'APK release sur un téléphone (le debug ne suffit pas :
R8 ne s'applique qu'à la release), et augmenter `versionCode` (entier, +1) et `versionName`
dans `medipote/build.gradle.kts`.

### Signature

La release est signée avec la clé décrite dans `medipote/keystore.properties` :

```properties
storeFile=medipote-release.jks
storePassword=…
keyAlias=medipote
keyPassword=…
```

Ces deux fichiers ne sont **jamais** versionnés (`.gitignore`). En CI, utiliser les
variables d'environnement `MEDIPOTE_STORE_FILE`, `MEDIPOTE_STORE_PASSWORD`,
`MEDIPOTE_KEY_ALIAS` et `MEDIPOTE_KEY_PASSWORD`. Sans clé, l'APK release est produit
non signé.

> **Garde la clé et son mot de passe en lieu sûr** (gestionnaire de mots de passe +
> une copie de sauvegarde). Sans elle, impossible de publier une mise à jour d'un APK
> déjà installé. Sur le Play Store, avec « Signature d'application par Google Play »,
> cette clé sert seulement de clé d'importation et peut être réinitialisée en cas de perte.

### Ce que fait le build release

| Optimisation | Effet |
|---|---|
| R8 (réduction du code et renommage, **sans** l'optimiseur) | APK ~6× plus petit que le debug |
| Suppression des ressources inutilisées | Images et layouts non utilisés retirés |
| Langues limitées au français | Les traductions des bibliothèques ne sont pas embarquées |
| Profil de référence (`baseline-prof.txt` + `profileinstaller`) | Code de l'app compilé à l'installation : premier lancement et défilement plus fluides |
| Fichiers `META-INF` superflus et rapport de dépendances retirés de l'APK | Quelques Ko de moins |
| Numéros de ligne conservés (`mapping.txt`) | Rapports de plantage lisibles |

Résultat : **APK de 3,8 Mo** (debug : 22 Mo).

### Le plantage au lancement des versions 1.0.0 et 1.0.1

Elles se fermaient dès l'ouverture, avant même que l'app ne démarre. Les widgets (Glance)
tiraient **WorkManager 2.7.1**, qui embarque **Room 2.2.5**. La règle R8 de Room 2.2.5
(`-keep class * extends RoomDatabase`) date d'avant le « mode complet » de R8, activé par
défaut dans les versions récentes d'AGP. Dans ce mode, garder une classe ne garde pas son
constructeur : `WorkDatabase_Impl`, créée par réflexion, n'en avait plus, et WorkManager
plantait pendant son initialisation (androidx.startup, avant `Application.onCreate`). La
version debug, sans R8, n'était pas touchée.

Corrections (1.0.2) :
- WorkManager 2.11.2 (Room récent, règles R8 à jour) déclaré explicitement ;
- règle de sécurité dans `proguard-rules.pro` :
  `-keep class * extends androidx.room.RoomDatabase { <init>(); }` ;
- rapport d'erreur installé dès `attachBaseContext`, pour capturer aussi ce type de plantage.

L'optimiseur de R8 reste désactivé (`-dontoptimize`) : APK de 3,8 Mo au lieu de ~2,2 Mo, mais
le dex livré peut être reconverti et exécuté hors appareil pour vérification (voir plus bas),
ce que l'optimiseur empêche. Il pourra être réactivé après des essais sur téléphone.

### 1.57.0 — les phases du sommeil (léger, profond, paradoxal)

- les phases de sommeil mesurées par la montre sont reprises de Health Connect : barre « Phases du sommeil » avec le temps passé en sommeil léger, profond et paradoxal,
  sous la dernière nuit et dans l'écran d'une nuit ;
- `SleepNight.stages` (liste vide par défaut : les anciennes sauvegardes se chargent comme avant) ; les nuits importées par 1.56 reçoivent leurs phases à la relecture de la semaine ;
  une nuit saisie à la main n'est jamais modifiée, et modifier les heures d'une nuit importée retire ses phases (elles ne correspondent plus) ;
- le message d'import dit si la montre a partagé les phases ou non ; non testé sur appareil : dépend de ce que Mobvoi écrit dans Health Connect.

### 1.56.2 — fréquence cardiaque : une moyenne par heure

- le pouls importé de Health Connect est résumé **par heure** (au lieu de 4 h) ; au premier import après la mise à jour, la semaine est relue en entier
  et les moyennes de 4 h des versions 1.55 et 1.56 sont remplacées sur la période relue ; les mesures saisies à la main ne sont jamais touchées.

### 1.56.1 — Health Connect : dire pourquoi le sommeil manque

- le message sous « Importer depuis Health Connect » précise maintenant pour le sommeil : autorisation manquante, aucune nuit trouvée sur 7 jours,
  ou sessions trouvées mais déjà notées / trop courtes (moins de 3 h). Aucun changement de règles d'import.

### 1.56.0 — Health Connect : lecture automatique et sommeil

- le sommeil de la montre (couchers, réveils, réveils de la nuit) devient des nuits dans « Sommeil » : une nuit déjà saisie à la main n'est **jamais** écrasée, les siestes (moins de 3 h) sont ignorées, aucun point pour une nuit importée ;
- relecture **automatique environ toutes les 30 min** (WorkManager) si Android propose la lecture en arrière-plan (`READ_HEALTH_DATA_IN_BACKGROUND`) ; sinon, import à chaque ouverture comme avant ;
- nouvelles permissions : `READ_SLEEP`, `READ_HEALTH_DATA_IN_BACKGROUND` (demandées à l'import) ; toujours aucune permission Internet ;
- l'intervalle est approximatif (Android décale en veille profonde ou économie d'énergie) ; lecture non testée sur appareil.

### 1.55.0 — reprendre les mesures de la montre depuis Health Connect

- Paramètres › Mesures de santé › **Depuis la montre** : bouton « Importer depuis Health Connect » (fréquence cardiaque, oxygène, respiration, tension), lecture seule ;
  puis import automatique à chaque ouverture, sur 7 jours au plus ; sans doublon (identifiants stables) ;
- la fréquence cardiaque est résumée par blocs de 4 h (moyenne), pour ne pas inonder la liste ;
- conversion pure dans `HealthImport` (testée) ; lecture dans `HealthConnectImport` (non testée sur appareil : dépend de ce que l'appli de la montre partage vraiment) ;
- permissions ajoutées : `READ_HEART_RATE`, `READ_OXYGEN_SATURATION`, `READ_RESPIRATORY_RATE`, `READ_BLOOD_PRESSURE` (demandées à l'import) ; toujours aucune permission Internet.

### 1.54.0 (montre 1.20.0) — respiration et pression depuis la montre

- la montre compte la respiration (30 s de touches, doublées en brpm, ou réglage à la main) et note la pression artérielle (deux nombres, −/+ par 1 ou 5) ;
- `WatchAction.RESPIRATION` et `BLOOD_PRESSURE` (nouveau champ `value2`, 0 par défaut : les anciennes montres restent lisibles) ;
- côté téléphone, ces gestes deviennent des mesures « Depuis la montre » et activent la mesure dans Paramètres.

### 1.53.0 — la respiration rejoint les mesures

- nouvelle mesure **Respiration** (respirations par minute, « brpm », repères d'adulte au repos 12 à 20) : saisie, courbe avec zone de repère,
  moyenne, rapport du médecin, et un conseil discret si elle est inhabituelle (30 ou plus, ou moins de 8) ;
- les noms des deux autres sont plus explicites : **Pression artérielle** (ex-« Tension ») et **Fréquence cardiaque** (ex-« Pouls ») ;
- les mesures restent à cocher dans Paramètres › Mesures de santé (aucune n'est affichée par défaut) ; les anciennes sauvegardes se chargent comme avant.

### 1.52.0 (montre 1.19.0) — lien Bluetooth direct avec la montre

Pour les montres qui ne se relient pas avec l'appli Wear OS de Google (TicWatch gérée par Mobvoi Health) :

- protocole partagé `BtProtocol` (module `medipote-sync`) : connexion RFCOMM courte, requête (bonjour + actions faites
  au poignet) puis réponse (confirmations, état, image du compagnon) ; testé avec des flux en mémoire ;
- téléphone : `BtLinkService`, service de premier plan « appareil connecté », qui écoute la montre ; **désactivé par défaut**,
  interrupteur « Lien Bluetooth direct » dans Paramètres › Montre ; toujours sans permission Internet ;
  nouvelles permissions : `BLUETOOTH_CONNECT` (demandée à l'activation), `FOREGROUND_SERVICE(_CONNECTED_DEVICE)` ;
- montre : `BtLink` ouvre la connexion vers le téléphone associé (à l'ouverture, après chaque action, au redémarrage et environ
  toutes les 30 min), avec la phrase d'état sur l'écran « pas encore reliée » ; permission `BLUETOOTH_CONNECT` demandée à l'ouverture ;
- le lien Google (data layer) reste utilisé quand il fonctionne ; les actions sont dédoublonnées par identifiant.

**Non testé sur de vrais appareils** (aucun Bluetooth dans l'environnement de construction) : seuls le protocole et les écrans le sont.

### 1.51.0 (montre 1.18.0) — la montre sonne la pilule, la fin de journée et le dossier MDPH, et note douleur et consommations

- **La montre sonne d'elle-même** (même loin du téléphone) : la limite de la pilule (« il reste un peu de temps » / « pilule oubliée »), la note de fin de journée et les tâches datées du dossier MDPH. Le téléphone envoie
  le titre et le texte (`WatchReminder.PILL_LIMIT`, `DAY_END`, `MDPH`, comme la protection périodique) ; la montre les sonne sans rien recalculer. Le téléphone garde sa copie hors de la montre seulement si la montre
  dit qu'elle sait les sonner (message d'accueil « 2 », `WatchLink.watchRingsExtras`) : une ancienne montre continue de recevoir la copie du téléphone, rien ne se perd.
- **🩹 Douleur** sur la montre : l'endroit (les derniers utilisés d'abord, puis tête, nuque, bas du dos, haut du dos, bas-ventre, tout le corps), puis l'intensité sur 10. La note entre dans le journal de douleur
  du téléphone à l'heure du geste, marquée « Depuis la montre » (`WatchAction.PAIN`). L'accueil de la montre montre le plus fort de la journée.
- **🍃 Consommations** sur la montre : ce que la personne suit (jamais « Autre », qui demande un nom) avec +1 ou −1 (+10 / −10 bouffées pour la vape) et le compteur du jour, sans jugement (`WatchAction.CONSUMPTION`).
  Un produit non suivi, ou inventé, est ignoré par le téléphone. Les compteurs repartent de zéro à minuit (`WatchSnapshot.countsDate`).
- Anciennes versions : les nouveaux champs ont des valeurs par défaut des deux côtés (`ignoreUnknownKeys`), une ancienne montre ou un ancien téléphone continuent de se parler.
- Installer la montre après le téléphone (voir « Construire et installer la montre »). La TicWatch Pro 5 (Wear OS 4) convient.

### 1.50.0 — un onglet pour suivre mon dossier MDPH

- **Une carte « 🧾 Dossier MDPH »** dans Soins (`soins:mdph`), avec cinq sections : **Avancement**, **À faire**, **Qui voir**, **Suivi**, **Infos**. Rien ne part nulle part : tout reste sur le téléphone.
- **Avancement** : on choisit ce qu'on demande (RQTH, AAH, carte mobilité inclusion, PCH, orientation, autre), puis cinq étapes (je prépare, j'ai envoyé, en cours d'examen, décision reçue, recours). Une barre de progression
  des tâches, « À faire en premier », et des dates : réponse attendue **en principe** 4 mois après l'envoi, recours **en principe** dans les 2 mois après la décision, toujours avec « vérifie sur le site de ta MDPH »
  (`Mdph.dateNotes`). Passer une étape coche ce qu'elle dit (envoyé, accusé de réception, décision).
- **À faire** : des tâches proposées selon ce qu'on demande (formulaire, projet de vie, certificat médical, journal de douleur, pièces d'identité, copies, envoi, suites…), cochables, avec une date facultative, plus
  **ses propres tâches**. Une tâche datée sonne à 9 h la veille ou le jour même (`AlarmKind.MDPH`, silencieuse en pause douce et pendant les heures calmes).
- **Qui voir** : une ligne par professionnel (médecin traitant, spécialiste, centre de la douleur, kiné, ergothérapeute, psy, assistant social, médecine du travail, emploi, MDPH, association), avec nom, téléphone, note
  (« ce que je veux demander »), vu ou non, et un **rendez-vous qui va dans l'Agenda** (`mdph_<id>`, « Dossier MDPH : <rôle> »). Appeler d'un appui.
- **Suivi** : un petit journal daté (ce qui s'est passé), le numéro de dossier, la MDPH du département, des notes libres ; raccourcis vers le journal de douleur, son PDF pour le médecin, et les documents.
- **Infos** : comment ça se passe, ce qu'on peut demander, sources officielles. Le texte « c'est la MDPH qui décide, les règles et délais changent selon les départements » reste visible.
- Données : `AppState.mdph` (`MdphFile`), absent des anciennes sauvegardes. La recherche trouve « mdph », « handicap », « rqth ».

### 1.49.0 — un corps plus fin, et une intensité pour chaque endroit

- **Une intensité par endroit** : dans une note, chaque endroit choisi a sa propre ligne de 0 à 10 (cervicales à 6, lombaires à 8). Avec plusieurs endroits, une ligne « Même intensité partout » donne le même
  chiffre à tous d'un seul appui. La note vaut son endroit le plus fort (`PainEntry.intensity`), et `PainEntry.levels` garde le chiffre de chaque endroit ; une ancienne note, sans chiffres par endroit,
  garde le sien pour tous. Un endroit sans chiffre empêche d'enregistrer, pour que rien ne soit noté « à 0 » par oubli.
- **Des endroits plus précis** (`PainPlaces`) : en plus des 37 zones du schéma, environ **120 endroits fins**, qui apparaissent sous une zone dès qu'on la choisit (« Préciser : Main droite »). Par exemple :
  paume, dos de la main, pouce, index, majeur, annulaire, auriculaire ; omoplate, clavicule, biceps, triceps, intérieur et extérieur du coude ; base du crâne, bas de la nuque, trapèzes ; lombaires hautes (L1–L3) et basses (L4–L5),
  sacro-iliaques, coccyx ; devant, arrière, extérieur et intérieur de la cuisse ; rotule, creux du genou, intérieur et extérieur du genou ; tibia, mollet ; cheville intérieure et extérieure, tendon d'Achille ; talon, voûte,
  plante, dessus du pied, gros orteil, autres orteils ; tempes, mâchoire (ATM), œil, oreilles, sinus ; sternum, seins, côtes, flancs, nombril, aines, pubis.
- **Une recherche d'endroit** sous le schéma : « genou », « pouce droit », « lombaires basses », « achille »… (accents et majuscules sans importance).
- Les noms s'accordent avec le côté (« Pouce droit », « Paume droite », « Rotule gauche »).
- Le suivi compte **chaque endroit avec son propre chiffre** (moyenne, plus forte) ; le rapport affiche « Cervicales, nuque (6/10), Bas du dos (lombaires) (8/10) » quand les endroits n'ont pas fait aussi mal.
- Tests : `V49Test` (endroits, accords, recherche, chiffres par endroit, résumé, rapport, anciennes notes), `V48ScreensTest` (chiffre par endroit, précisions, recherche).

### 1.48.0 — le journal de douleur

- **Suivi › Corps › 🩹 Douleurs** (`PainPanel`, `PainEntryScreen`) : une note chaque fois que ça fait mal, autant qu'on veut dans la journée. Chaque note a **l'heure** (modifiable,
  même plus tard), **l'endroit** sur le corps, **l'intensité de 0 à 10**, et, si on veut, **comment c'est** (élancement, brûlure, étau, décharge, fourmillements, engourdissement, crampe,
  sourde, pulsation, raideur), **ce que ça rend difficile** (dormir, marcher, rester debout ou assis, porter, se laver, cuisiner, travailler, conduire, se concentrer, escaliers, saisir) et un mot.
- **Le corps, plus fin** (`PainZone`, `PainMap`) : face et dos à toucher, ou la liste par région en dessous (pour les petits endroits et les lecteurs d'écran). **Dos** : cervicales, dorsales hautes et basses,
  lombaires, sacrum et coccyx, fessiers. **Bras** : épaule, bras, coude, avant-bras, poignet, main, droite et gauche. **Jambes** : hanche, cuisse, genou, jambe (tibia, mollet), cheville, pied, droite et
  gauche. Et la tête, le visage, le cou, la poitrine, le ventre, le bassin, « tout le corps ». Plusieurs endroits peuvent partager une note.
- **Le suivi** : sur 7, 30 ou 90 jours, le nombre de notes et de jours avec douleur, l'intensité moyenne et la plus forte, les notes à 7/10 ou plus, les endroits les plus notés (avec leur moyenne), le
  moment de la journée, ce que ça a rendu difficile ; une courbe de la douleur la plus forte de chaque jour (de chaque semaine au-delà d'un mois) ; les dernières notes, à rouvrir.
- **Ce qui va avec** : « Ce qui change tes jours » compare maintenant aussi la **douleur** (la note la plus forte du jour) : après une nuit courte, un soir de café, les jours de peu d'eau… avec les mêmes minimums de jours.
- **Pour un dossier MDPH** : un encart dit que c'est le certificat médical, rempli par le médecin, qui compte avant tout, que le journal montre la fréquence, l'intensité et la gêne dans la vie de tous les jours, et ne garantit aucune décision.
  « Préparer mon journal de douleur » ouvre le rapport PDF avec **seulement** le journal, sur 6 mois (1 mois à 1 an au choix) : faits (période, nombre de notes, jours avec douleur, moyenne, maximum, moment le plus fréquent),
  tableau des endroits, ce que ça a rendu difficile, courbe, puis les notes elles-mêmes (les 200 plus récentes), avec la mention « observations, pas un diagnostic ». Il se coche aussi dans le rapport habituel.
- « + Noter » : « Une douleur ». La recherche trouve « douleur », « dos », « cervicales », « mdph »…
- Une mention de prudence reste visible sur la note : douleur nouvelle, très forte, avec fièvre, perte de force ou de sensibilité, ou dans la poitrine : voir un médecin, ou le 15 en urgence.
- Tests : `V48Test` (corps, nettoyage des notes, résumé, comparaison des jours, rapport), `V48ScreensTest`.

### 1.47.0 — une plage horaire qui passe minuit

- **Une prise peut se prendre « entre 23 h et 2 h du matin »** : dans le réglage d'une prise, « Dans une plage » accepte une fin avant le début. Elle compte alors pour le lendemain
  (« 02:00 (après minuit) »). Une plage dure moins de 24 h. La prise reste celle du jour où elle commence, même prise après minuit.
- `DoseTime.untilMinute` compte depuis le début du jour de la prise : 02:00 le lendemain vaut 1560 (23:00 à 02:00 = 1380 à 1560). Aucun changement pour les plages du jour
  et pour ce qui était déjà enregistré ; une fin avant le début qui traînait dans une ancienne sauvegarde reste une heure fixe.
- Le reste suit : la prise reste proposée sur l'accueil après minuit (elle est « d'hier » mais encore possible), « à l'heure » sur toute la plage et jusqu'à 30 minutes après sa fin,
  possible jusqu'à 4 heures après la fin, puis manquée ; le rappel « avant la fin » sonne 30 minutes avant (01:30) ; la montre reçoit la fin sous forme de date et d'heure (déjà le cas) ;
  l'écart avec les autres médicaments (précautions) tient compte du passage de minuit.
- Tests : `V47Test` (étiquettes, fin le lendemain, états avant et après minuit, prise tardive, rappels, anciennes données).

### 1.46.0 — pilule oubliée : le délai, les bons réflexes, les rappels

- **« J'ai oublié ma pilule : que faire ? »** (`PillMissedScreen`, route `pill_missed`, bouton sur la carte Pilule, dans la recherche et dans la notification du
  délai dépassé) : quelques questions (type de pilule, retard, où en est la plaquette, rapport sans préservatif, vomissement ou forte diarrhée), puis des
  étapes numérotées. Les réponses ne sont pas gardées. Un numéro d'aide est toujours là : le Planning familial, 0 800 08 11 11 (gratuit, anonyme).
- **Le délai pour rattraper, selon le type de pilule** (`PillType`, réglé dans « Ma pilule ») : 12 h pour la pilule combinée et le désogestrel, 3 h pour le
  lévonorgestrel seul (microdosée), 24 h pour la drospirénone seule ; « je ne sais pas » prend le plus court (3 h). La carte Pilule dit « tu peux encore la
  prendre jusqu'à 09:00 sans perdre en protection ». Ce qui avait été réglé avant est déduit (désogestrel connu, rythme sans pause = délai le plus court, le reste = combinée).
- **Les consignes** (`PillMissed.advise`, pures et testées) : dans le délai, on la prend maintenant et il n'y a rien d'autre ; au-delà, ou 2 comprimés oubliés,
  ou vomissement : on la prend, préservatif 7 jours, et selon la plaquette : début de plaquette → contraception d'urgence si rapport sans préservatif ; milieu → pas
  d'urgence pour un oubli si les 7 comprimés d'avant ont été pris, oui pour deux oublis ; fin de plaquette → on enchaîne sans pause ni placebos ; pause ou placebos → rien à rattraper.
  Les pilules sans pause : au-delà du délai, préservatif 7 jours et urgence si rapport. La contraception d'urgence est expliquée (lévonorgestrel jusqu'à 3 jours,
  ulipristal jusqu'à 5 jours, stérilet au cuivre jusqu'à 5 jours, sans ordonnance en pharmacie, gratuite pour les mineures ; test de grossesse 3 semaines après).
- **Deux rappels de plus pour la pilule** (`AlarmKind.PILL_LIMIT`) : « il reste un peu de temps » une heure avant la fin du délai (une demi-heure pour 3 h), et « pilule
  oubliée ? voici quoi faire » à la fin du délai, seulement si elle n'est pas prise. Ils ne sont pas coupés par les heures calmes ; une pause des rappels de prises les coupe.
- **Une pilule peut être notée dans son délai** : le comprimé de 21 h pris à 8 h le lendemain compte comme pris en retard, plus comme oublié (jusqu'à 12 h après l'heure prévue).
- Tout est général, prudent, et **à faire relire par un professionnel de santé** : la notice de la pilule et le pharmacien passent toujours avant, et l'écran le dit.
- Tests : `V46Test` (délais, types, phases, consignes, détection, délai de saisie, rappels), `V46ScreensTest`.

### 1.45.0 — mes boissons : banque, étiquette, eau contenue, sucre

- **Banque de boissons** (`Beverages.BANK`, 28 boissons génériques, sans marques) avec leurs valeurs typiques pour 100 ml : eau, tisane, thé, café, expresso,
  sodas (sucrés et sans sucre), thé glacé, jus, nectar, smoothie, sirop, laits (entier, demi-écrémé, écrémé, soja, avoine), chocolat chaud, boissons
  énergisantes, boisson de l'effort, bière, vin. Chacune a ses tailles usuelles (canette 33 cl, verre 25 cl, expresso 3 cl…) et une autre quantité en ml.
  Une carte dit ce que contient la portion (kcal, sucres libres, morceaux de sucre, eau) **avant** de l'ajouter.
- **Mes boissons** : on décrit sa boisson comme une étiquette, pour 100 ml : énergie, matières grasses (dont saturées), glucides (dont sucres), protéines, sel,
  et si on veut la part d'eau et la caféine. Le reste compte pour 0 ; la part d'eau, si elle manque, est déduite (ce qui n'est ni gras, ni glucide, ni protéine,
  ni sel). Modifiable ; « ranger » la met de côté sans changer ce qui a été bu avec (`CustomDrink`, `WaterSettings.customDrinks`).
- **L'eau contenue** (`Water.ml`) : chaque boisson compte pour l'eau qu'elle contient (un soda de 33 cl ≈ 29 cl), l'alcool pour rien, une boisson chaude seulement
  si on l'a choisi ; réglage « ne compter que l'eau et les tisanes ». **Les points de l'eau** (`Water.rewardMl`) restent pour l'eau, les tisanes, le thé et le
  café sans sucre : un soda n'en rapporte jamais. Ce qui avait été noté avant est de l'eau (`Drink.kind` vaut « water » par défaut).
- **Le jour en nutriments** (`Beverages.totals`) : eau contenue, sucres libres en g et en morceaux (5 g), énergie, matières grasses (dont saturées), glucides (dont
  sucres), protéines, sel, caféine. Repère de l'OMS (moins de 10 % de l'énergie en sucres libres, environ 50 g ; 25 g pour un bénéfice de plus) donné comme un repère. Les sucres
  libres sont les ajoutés et ceux des jus et sirops, pas le lactose du lait. **Seulement les boissons** : rien sur l'alimentation, et le texte le dit.
- **Le lien avec le reste** : « beaucoup de sucre dans les boissons » (50 g ou plus) est un facteur automatique des nuits (`auto_sugar`) et des jours (`sugar_high`) :
  « Ce qui change tes nuits » et « Ce qui change tes jours » le comparent comme les autres, avec les mêmes minimums de jours.
- Mes chiffres › Habitudes : sucres libres par jour, jours à 50 g ou plus, énergie et caféine par jour. « + Noter » : « Une autre boisson ». La recherche trouve « soda », « sucre »…
- L'alcool des boissons (bière, vin) reste dans ses compteurs à lui : rien n'est doublé.
- Tests : `V45Test` (banque, eau contenue, anciennes sauvegardes, nutriments, points, boissons perso, facteur sucre, comparaison des nuits), `V45ScreensTest`.

### 1.44.1 — plus de limite de 16 h entre le coucher et le réveil

- Une très longue nuit (16 h, 18 h…) s'enregistre : le blocage « Plus de 16 h entre le coucher et le réveil » est supprimé. Un petit mot discret
  demande seulement « c'est bien ça ? » au-delà de 16 h (`Sleep.longNotice`), sans rien bloquer. Seule une journée entière ou plus (24 h) est refusée.
- Le coucher se place maintenant par rapport au réveil (`Sleep.bedtimeFor(date, coucher, réveil)`) : le dernier coucher avant le réveil, quelle que soit la durée.
  Avant, la bascule à midi refusait certains sommeils qui commençaient le matin (par exemple 11 h → 3 h le lendemain).
- Tests : `SleepTest` (16 h, 18 h, sommeil commencé le matin, 24 h, heures identiques).

### 1.44.0 — cigarette et vape séparées, habitudes comparées à la consommation

- **Cigarettes et vape sont deux produits** (`ConsumptionKind.TOBACCO` = cigarettes, nouveau `VAPE`) : chacun son compteur, sa semaine, ses jours sans.
  Ce qui avait été noté en « tabac » reste, comme cigarettes ; qui suivait le tabac se voit proposer la vape à côté, jusqu'à ce qu'il la retire.
- **La vape en nicotine** (`VapeSettings`, carte « Vape ») : on note des **bouffées** (−10 / −1 / +1 / +10) et/ou le **liquide utilisé** (par demi-ml).
  Le dosage du liquide (mg/ml : 0, 3, 6, 12, 18, 20 ou une valeur précise) et le liquide par bouffée (0,01 à 0,05 ml) se règlent dans la carte.
  nicotine = bouffées × liquide par bouffée × dosage, plus le liquide noté × dosage. La nicotine est calculée **au moment de la note**, avec le
  liquide d'alors : changer de flacon ne réécrit pas le passé.
- **Équivalent en cigarettes, toujours en fourchette et avec ≈** (une cigarette fait absorber environ 1 à 2 mg) : « ≈ 12 mg de nicotine, soit ≈ 6 à 12
  cigarettes ». Un ⓘ dit que c'est une estimation (appareil, puissance, type de liquide) qui peut varier du simple au double. Pas de verdict.
- Cigarettes et vape partagent le facteur « nicotine » de Ma soirée : retirer la vape garde le facteur tant qu'il reste des cigarettes.
- **Habitudes selon la consommation** (`ConsumptionHabits`) : pour chaque produit suivi, ce qui change dans l'eau, les prises à l'heure, l'heure du
  coucher, l'heure du lever et les siestes, **le jour même et le lendemain**, « avec » et « beaucoup » (3 verres ou plus, ou le quart le plus fort).
  Minimum 5 jours de chaque côté et un écart qui compte (300 ml d'eau, 15 points de prises à l'heure, 30 min, 0,4 sieste) ; au plus 3 résultats par produit
  et 6 en tout. La nicotine compte en cigarettes, la vape au milieu de la fourchette.
- **Semaine après semaine** : 8 semaines en barres par produit, et les liens entre semaines (moral, sommeil, eau, prises à l'heure) quand il y a au moins
  6 semaines et un lien net (r ≥ 0,55). Dit toujours « ça va ensemble », jamais « ça cause ».
- Ma période, rapport du médecin (si la partie est cochée) et « + Noter » (+10 bouffées) suivent.
- Tests : `V44Test` (séparation, migration, mg et équivalent, flacon, retrait, facteur partagé, comparaisons, semaines), `V44ScreensTest`.

### 1.43.0 — suivre ses consommations, si on le veut

Pour qui veut en garder trace, sans pression : alcool, tabac ou vape, cannabis, autres produits (avec leur nom).

- **Caché par défaut** : rien n'apparaît tant qu'on ne l'a pas activé (Paramètres › Mesures de santé › Habitudes, ou le petit lien
  « Suivre aussi d'autres habitudes ? » sous l'eau). On choisit ce qu'on suit. Activer le suivi allume aussi les facteurs « Substances » de
  Ma soirée, pour que les comparaisons fonctionnent (`Settings.consumption`, `AppState.consumptions`).
- **Suivi › Habitudes › Mes consommations** (`ConsumptionPanel`) : une carte par produit, un compteur du jour (− / +), la semaine en clair
  (« 6 verres · 3 jours sans ») ; pour l'alcool, un ⓘ explique le verre standard et le repère de santé publique (10 par semaine, 2 par jour,
  des jours sans), sans couleur ni verdict. **Pas de points, pas de série, pas de score** ; un jour sans note compte comme un jour sans
  (depuis le jour où le suivi a été activé).
- **Lien avec les nuits et les jours** : chaque quantité alimente « Ma soirée » (`alcohol=little/lots`, `nicotine`, `cannabis`, `drug`), donc
  « Ce qui change tes nuits » et « Ce qui change tes jours » comparent sans rien retaper, avec le même seuil minimum de jours.
  `Consumptions.effects` en extrait les phrases (jamais comme des causes), montrées dans Habitudes › Mes chiffres.
- **Ma période** : une ligne par semaine notée (`EventKind.HABIT`).
- **Rapport du médecin** : seulement si la partie « Sommeil : facteurs plus personnels » est cochée, avec les quantités et les jours sans.
- **Avec tes traitements** : notes générales (alcool et somnifères / metformine / paracétamol, tabac et pilule à œstrogènes, cannabis et
  médicaments qui endorment), derrière un ⓘ qui rappelle de les faire relire par un pharmacien.
- **Besoin d'en parler ?** : Tabac Info Service 39 89, Alcool Info Service 0 980 980 930, Drogues Info Service 0 800 23 13 13 : seulement
  quand on appuie.
- « + Noter » : une consommation en deux appuis ; Noter ma journée : un lien vers Mes consommations quand elles sont suivies.
- **Correction** : le conseil d'horaire du zolpidem et du zopiclone remplaçait leur avertissement sur l'alcool ; les deux s'affichent maintenant.
- Tests : `V43Test` (compteurs, lien avec Ma soirée, jours sans, notes, comparaisons, frise, rapport), `V43ScreensTest`.

### 1.42.0 — « + Noter » partout, « Noter ma journée », un seul rappel du soir

- **« + Noter » sur tous les onglets** (Soins, Suivi, Bilan, Moi), comme sur l'accueil : humeur, médicament « si besoin », nuit, sieste,
  eau, protection, mesure, symptôme, journée douce, journal, rendez-vous, et deux nouveautés : **Noter ma journée** et **Ma soirée**.
  Les actions (`QuickAddActions`) sont construites une seule fois et partagées par l'accueil et le bouton des onglets.
- **Noter ma journée** (`NoteDayScreen`, route `note_day`) : la nuit, l'humeur, la forme, l'eau (un tap par verre), la soirée, un
  symptôme (si le suivi est activé) et un mot de journal sur une seule page, avec ✓ sur ce qui est déjà noté. Rien d'obligatoire.
  `DayEnd` (domaine pur) liste les éléments d'un jour et ce qui reste à noter.
- **Un seul rappel en fin de journée** (`Settings.dayEnd`, désactivé par défaut, réglé dans Rappels › Fin de journée) : une seule
  notification (`AlarmKind.DAY_END`) qui ouvre « Noter ma journée ». Quand il est activé, il **remplace** le rituel du soir et le petit mot
  « doucement vers la nuit ». Il ne sonne pas si l'humeur du jour est déjà notée, se tait pendant une pause des rappels et attend la
  fin des heures calmes. Le texte dit seulement ce qui est ouvert (« humeur, forme, eau… »), sans reproche. Le rituel du matin et
  le récap ne changent pas.
- La recherche trouve « Noter ma journée » et le réglage.
- Tests : `V42Test` (domaine, planificateur, pause, heures calmes, anciennes sauvegardes), `V42ScreensTest` (page, panneau).

### 1.41.0 — des pages plus calmes : (i), sections repliables, réglages qui se cherchent

- **Boutons ⓘ** : une explication longue (méthode, précaution, « pourquoi ») passe derrière un petit ⓘ au lieu de prendre de la place.
  Automatique pour les sous-titres des cartes de chiffres et pour la ligne d'aide d'un réglage (plus de 48 caractères). **Jamais pour un
  avertissement** : ce qui commence par ⚠️ (écart entre deux prises, pause des rappels de prises…) reste affiché ; les numéros d'urgence
  et les alertes de sécurité n'utilisent pas ce mécanisme.
- **Sections repliables** : un appui sur le titre d'une carte de chiffres la plie ou la déplie ; le choix est **retenu**
  (`Settings.closedFolds`, `Folds`/`LocalFolds`, composants `Fold` et `FoldHeader`).
- **Un réglage = une ligne** : la phrase d'aide d'un interrupteur est derrière un ⓘ quand elle est longue.
- **⚙️ Réglages dans chaque sujet** : une pastille en fin de ligne d'onglets de Sommeil, Corps, Esprit, Habitudes et Carnet de santé
  ouvre directement le bon groupe de réglages (Cycle ouvre le profil, où se règle le cycle).
- **Chercher un réglage** : un champ en haut des paramètres (`SettingsIndex`) ; « eau », « batterie », « sombre », « montre »… ouvre le
  bon groupe. Les accents et les majuscules ne comptent pas ; tous les mots tapés doivent correspondre.
- Tests : `V41Test` (règle du ⓘ, recherche, index complet, sauvegarde), `V41ScreensTest` (pliage mémorisé, ⓘ, recherche).

### 1.40.0 — l'appli rangée par sujets

Rien n'est retiré : tout est regroupé par sujet, avec les mêmes écrans qu'avant.

- **Suivi par sujets** : 🌙 Sommeil, 🌡️ Corps (symptômes, mesures), 🩸 Cycle, 💛 Esprit (journée douce, ressenti et soutien), 🍃 Habitudes (eau)
  et 📖 Journal (journal, calendrier). Chaque carte a ses sections en pastilles : **Noter · Mes chiffres · Aide**.
- **Bilan** (nouvel onglet) : statistiques, Ma période, Comprendre, Mon année et le rapport pour le médecin.
- **Mieux-être n'est plus un onglet** : il est dans Suivi › Esprit ; les anciens liens y mènent.
- **Carnet de santé** : une seule carte (Documents, Vaccins, Analyses, Fiche d'urgence, Rapport).
- **Moi** plus léger : compagnon (Boutique, Badges), profil, réglages, sauvegarde.
- **Un chiffre, une place** : les statistiques par sujet vivent sur la page du sujet (`SubjectStats`) ; l'accueil de Statistiques garde
  la vue d'ensemble et les traitements ; l'eau se détaille dans Habitudes seulement.
- **Une couleur par sujet** (`Subjects.color`) : pastille des cartes et filet sous la barre.
- **Mémoire de position** : chaque onglet se rouvre là où tu étais (pendant la session).
- `Subjects.resolve` : table de correspondance des anciennes clés (cartes devenues sections) ; épingles, recherche, notifications et
  raccourcis arrivent au bon endroit. La recherche pointe maintenant sur la section exacte.
- Tests : `V40Test` (correspondances, couleurs, cartes), `V40ScreensTest` (sections, lien, mémoire) ; les tests de statistiques
  et de cartes suivent le nouveau rangement.

### 1.39.0 — beaucoup plus d'objets pour le compagnon

- La boutique passe de 61 à **180 objets** : couleurs (21, dont des dégradés), chapeaux (32), lunettes (15), cou (20), jouets (21), effets (13),
  décors (20) et **quatre nouvelles catégories** : visage (12), pieds (8), dos (8) et motifs (10, dessinés à l'intérieur du corps).
  Les prix montent jusqu'à 600 pts pour qu'il reste toujours quelque chose à viser.
- `PetGeo` : la géométrie du corps (dôme de la tête, yeux, bouche, pieds) d'où tout ce qui se porte est placé, donc ça suit le
  squash, le saut et le balancement. Le bandeau et le casque audio épousent maintenant la tête.
- Corrections : jouets posés à gauche, dans l'image et loin de la plante (pilule, bocal, tasse, trophée, lanterne), cravate et
  stéthoscope qui dépassaient du corps, agrafes de la cape, bulle de faim qui chevauchait les grands chapeaux.
- `PetItemsTest` : chaque objet est dessiné, change bien le compagnon et reste dans l'image ; toute la garde-robe d'un coup, dans
  chaque humeur et chaque stade.

### 1.38.0 — Vaccins

- `Vaccines` : calendrier simplifié des vaccinations françaises pour adultes (DTP : rappels à 25, 45, 65 ans puis tous les 10 ans ;
  grippe et Covid-19 chaque automne dès 65 ans ou à risque ; pneumocoque ; zona 2 doses dès 65 ans ; ROR 2 doses pour les nés depuis
  1980 ; HPV de 11 à 19 ans). L'âge vient de `Profile.birthYear` (ou de l'âge du profil, à un an près). **Règles à faire relire par
  un professionnel de santé** (texte dans l'écran).
- `AppState.vaccinations` (date, note), `Profile.vaccineRisk`, `Settings.vaccineReminders`.
- Rappel doux le 15 octobre à 10 h pour la grippe et le Covid-19 (`AlarmKind.VACCINE`) tant que la dose de la saison n'est pas notée,
  et un mot sur l'accueil quand un vaccin est « à faire ».
- Une porte : carte « 💉 Vaccins » de la page Soins, à côté du Carnet de santé.

### 1.37.0 — Ma période

- `Timeline` : une ligne de temps avec le sommeil (barres), le moral (points) et les symptômes (bande), et les événements marqués :
  débuts / fins / changements de dose de traitement (`Treatment.changes`), analyses, rendez-vous passés, maladies (regroupées),
  nuits blanches, périodes difficiles (3 jours de suite de moral bas ou de symptôme fort), début des règles.
- « Avant / après » d'un changement de traitement : moyennes des 14 jours avant et des 14 jours depuis (sommeil, moral, forme,
  chaque symptôme suivi, eau), au moins 5 jours notés de chaque côté, au moins une semaine de recul ; formulé comme des repères,
  pas des conclusions.
- Une seule porte : carte « 🕰️ Ma période » de la page Suivi (et la recherche).

### 1.36.0 — « Ce qui change tes jours »

- `DayFactors` : le moteur de comparaison de « Ma soirée » étendu à l'humeur, la forme physique, l'énergie et chaque symptôme suivi.
  Facteurs : la nuit qui précède (courte, peu reposante, réveils), le soir d'avant (`SleepFactors`), peu d'eau, règles / phase lutéale.
  Trois mois de notes ; au moins 5 jours avec et 5 sans ; écart d'au moins 0,7 point sur 5 (0,5 sur 3 pour l'énergie) ;
  jamais présenté comme une cause. Facteurs « plus personnels » masqués tant qu'ils ne sont pas activés.
- `AppState.energyLog` : l'énergie de chaque jour est gardée un an (avant, seule celle du jour existait).
- Affichage : carte « 🔍 Ce qui change tes jours » dans Statistiques › Symptômes et › Bien-être ; et, sur la page d'un symptôme,
  « D'après tes notes » dans « Chez toi, ça peut venir de… ».

### 1.35.0 — des prises liées au repas, au réveil, au coucher ; des rappels qui suivent les habitudes

- `DoseTime.anchor` / `offsetMinutes` + `Settings.routine` (réveil, petit-déjeuner, déjeuner, dîner, coucher). `minuteOfDay` garde
  l'heure calculée, donc planification, clés de prise, montre et widgets n'ont pas changé. `Routines.sync` (appliqué dans
  `AppRepository.update`) recale les prises liées quand une heure habituelle change et déplace avec elles les prises déjà données.
- Éditeur : « Selon mes repas » (ancre + écart) ; Paramètres › Rappels : « Mes repas et mon réveil » (réveil habituel proposé
  d'après les nuits, au moins 5 nuits).
- `Habits` : médiane des écarts entre l'heure prévue et l'heure réelle des 3 dernières semaines (au moins 7 prises, écart stable de
  20 min ou plus) → carte sur l'accueil « on décale le rappel ? » ; « Pas maintenant » = silence pendant un mois. Jamais pour les
  plages, les prises liées, les « si besoin » ni la pilule.

### 1.34.0 (téléphone) · 1.17.0 (montre) — l'eau en millilitres

- `DayEntry.drinks` (heure, quantité, boisson chaude) : le total est la somme des boissons. Les verres notés avant restent lus
  à la taille du verre de la personne puis sont repliés en une ligne au premier ajout (`Water.normalized`).
- `WaterSettings.goalMl` (0 = suit les anciens verres × leur taille), `countHotDrinks`. Points par tranche de 250 ml, jusqu'au double
  de l'objectif ; retirer une boisson ne reprend pas les points et ne les fait pas payer deux fois.
- Le bouton « verre » des notifications, widgets et de la montre note un verre à la taille du verre ; l'affichage est en L.
- Montre : `WatchSnapshot.waterMl/goalMl/glassMl` (une ancienne montre continue d'afficher des verres).

### 1.33.0 — Ma soirée : ce qui change les nuits

- `SleepFactors` : une trentaine de facteurs rangés par thème (boissons, repas, soirée, autour du lit, plus personnel), avec
  précisions (café après 16 h), choix uniques (quantité, heure du repas), texte libre (« quelle substance ? »), facteurs à soi.
  Les anciennes étiquettes des nuits sont reprises. Stockage : `AppState.evenings` (soirée → facteurs), lu avec la nuit suivante.
- Saisie : fiche de nuit (section « Ma soirée ») et carte « 🌆 Ma soirée » de la page Sommeil, sans attendre le matin.
- Facteurs repérés sans saisie : humeur, symptômes, eau, prise tardive, phase du cycle, rapport noté dans le journal du cycle.
- Analyse prudente (`SleepFactors.effects`) : nuits avec / sans, au moins 5 de chaque côté, écart d'au moins 30 min de sommeil,
  10 min d'endormissement ou 0,5 point de note ; trois mois de nuits ; jamais présenté comme une cause.
- Confidentialité : substances et rapport sexuel cachés tant qu'ils ne sont pas activés ; jamais dans le rapport pour le médecin
  sauf l'option « Sommeil : facteurs plus personnels » (décochée par défaut).

### 1.32.0 (téléphone) · 1.16.0 (montre) — une plage horaire par prise

- `DoseTime.untilMinute` / `remindEnd` : une prise peut être « à heure fixe » (comme avant, sans rien changer aux sauvegardes
  existantes) ou « dans une plage » (début–fin). La clé de la prise reste celle de l'heure de début.
- Toute la plage compte « à l'heure » (`Rules.statusFor(début, fin, prise)`) ; le retard se mesure depuis la fin ; le délai
  de rattrapage part de la fin.
- Rappel au début de la plage (`DOSE`), puis, si la personne l'a choisi, un seul rappel 30 min avant la fin
  (`AlarmKind.WINDOW_END`) tant que la prise n'est pas faite. Pas de relance « 30 min après » pour les plages.
- Les prises « si besoin » n'ont pas de plage. Le voyage décale toute la plage ; l'écart entre traitements prend le pire cas.
- Montre : `WatchDose.until`, rappel `WINDOW_END`, état « à prendre » jusqu'à la fin de la plage (montre 1.16.0 ; une ancienne
  montre ignore la plage et sonne au début).

### 1.31.0 — où ça fait mal, précautions, scan de boîte

- Schéma du corps (face / dos) sous chaque symptôme noté, zones dans les statistiques du mois et le rapport médecin.
- Précautions par médicament et écarts entre traitements (`Precautions`), alerte en tête de la liste.
- Scan de boîte : `play-services-code-scanner` 16.1.0 (scanner exécuté par Google Play services, sans permission d'appli) +
  `assets/cip.dat` (CIP13 → nom, BDPM, Licence Ouverte 2.0) à régénérer avec `python3 medipote/tools/build_cip_directory.py`.
  Vérifier après build que l'APK ne déclare toujours **pas** `INTERNET` (voir ci-dessous) ; non testé sur un vrai téléphone.

### 1.28.0 — Comprendre

- Nouvelle carte « 🔎 Comprendre » (Suivi) et page « Chez toi, ça peut venir de… » sur chaque symptôme : ce qui peut l'expliquer
  dans ton contexte, avec les chiffres de tes notes (sommeil, cycle, eau, traitement récent, prises manquées, fièvre, tension,
  maladie, conditions suivies, symptômes qui reviennent ensemble ou à une phase du cycle).
- « Faut-il consulter ? » : des règles prudentes (symptôme fort plusieurs jours, presque tous les jours, depuis deux semaines, qui
  s'aggrave ; plusieurs symptômes à la fois ; tension, pouls, température, saturation, poids ; nuits blanches ou très courtes ;
  règles absentes ou cycles hors des repères ; moral bas ; prises souvent manquées). Trois niveaux : à évoquer au prochain
  rendez-vous, prends rendez-vous, appelle le 15 (boutons 15 et 112). Un bandeau sur l'accueil prévient (désactivable dans
  Paramètres › Ce qui m'accompagne › Comprendre) ; « Je l'ai vu » met de côté une semaine, jamais une urgence.
- Conseils pour ton cycle (selon la phase et ton journal) et pour ton sommeil (selon tes nuits), sans médicament.
- Ce n'est pas une IA générative : des règles écrites à la main, testées (dont un test qui interdit tout nom de médicament, de
  diagnostic ou de consigne sur le traitement), exécutées sur le téléphone, sans Internet. Les seuils sont prudents et à faire
  relire par un professionnel de santé.

### 1.27.2 — les nuits blanches, dites dans les statistiques

- Une nuit blanche compte toujours pour 0 h dans la moyenne de sommeil, et n'atteint jamais l'objectif ; elle est maintenant
  nommée : « Nuits blanches : N, sur X nuits notées » dans Suivi › Sommeil et Statistiques › Sommeil, et dans le rapport pour le médecin.

### 1.27.1 — la nuit blanche

- Sommeil : « 🌙 Nuit blanche, je n'ai pas dormi » en un toucher, ou le réglage « Nuit blanche » dans l'éditeur d'une nuit.
  Elle compte pour 0 h de sommeil, sans fausser l'endormissement, l'efficacité ni les horaires habituels.
- Elle se modifie si le sommeil est finalement venu : « Finalement, je me suis endormi·e plus tard… » demande l'heure
  d'endormissement, la nuit devient une nuit normale (l'attente compte comme temps pour s'endormir) et le réveil se règle.

### 1.27.0 — se mettre en pause, retrouver ses jours, changer de téléphone

- Pause des rappels (Paramètres › Rappels) : jusqu'à demain matin, 3 jours ou 1 semaine. L'eau, le stock, les rituels, le récap
  et le sommeil se taisent ; les prises et les rendez-vous sonnent toujours, sauf si on ajoute « Aussi les rappels de prises »
  (désactivé par défaut, avec un avertissement). Un bandeau sur l'accueil rappelle la pause ; la montre suit.
- « 💡 Une idée, un souci ? » (Paramètres › Aide, ou la loupe) : une liste locale, avec l'écran où l'on était, qu'on peut partager
  en texte. Rien n'est envoyé par l'appli.
- Calendrier (Suivi) : le mois d'un coup d'œil, avec des points pour les prises, l'humeur et les symptômes ; un jour sans point
  est juste un jour sans note. Toucher un jour l'ouvre.
- « ✅ Ordonnance renouvelée » sur la fiche d'une ordonnance : les rappels s'arrêtent, +5 points une seule fois.
- Sauvegarde : guide « Je change de téléphone » en cinq étapes et « Tester une sauvegarde » (le fichier est ouvert et décrit,
  sans rien changer).

### 1.26.1 — un petit tour plus aéré

- Le petit tour passe de sept à cinq pages : une idée et quelques mots par page, plus d'espace.

### 1.26.0 — un accueil à ta mesure

- « Accueil du moment » (Paramètres › Mon accueil, facultatif) : le matin, la journée et le soir ne mettent pas en avant les
  mêmes blocs ; le reste attend sous « Voir plus », rien n'est masqué pour de bon.
- Raccourcis : un appui long sur une carte d'un onglet l'épingle sur l'accueil (quatre au plus) ; un appui long sur un
  raccourci le retire. Gérables aussi dans « Mes cartes ».
- Rangement selon l'usage : les cartes ouvertes le plus souvent passent devant et, après deux semaines, une carte jamais
  ouverte est proposée au rangement (« Ranger » ou « Garder », jamais sans demander). Décompte local, désactivable.
- Paramètres en neuf groupes qui s'ouvrent d'un toucher, un seul à la fois ; la recherche ouvre le bon groupe.
- Mode sobre (Paramètres › Jeu et récompenses) : plus de points, de série, de badges ni de boutique à l'écran ; le suivi
  est le même et les points continuent d'être comptés sans bruit.

### 1.25.0 — tout trouver tout de suite

- Recherche dans l'appli (loupe + cœur dans chaque barre) avec les mots de tous les jours, tes traitements, rendez-vous,
  documents, réglages et quelques actions ; elle dit où vit chaque chose et l'ouvre sur la bonne carte.
- Une seule place par chose : « Ça ne va pas » et « Respirer » ne sont plus répétés dans « + Noter » et Mieux-être ;
  « Jour par jour » est fusionné avec le journal. Chaque carte ouverte montre l'onglet où l'on est.
- Petit tour de la première fois (sept pages, facultatif, à revoir dans Paramètres › Aide) avec « Qu'est-ce qui compte pour toi ? »
  qui range d'emblée les cartes dont on n'a pas besoin.
- Texte de bienvenue adouci (plus de « il tombe malade »). Correctif : finir la création du profil ne renvoie plus à l'accueil
  avant le tour.

### 1.24.0 — l'aide au sommeil et des points pour prendre soin de soi

- « 🌙 Nuit difficile ? » dans Sommeil : écran sombre et chaud, deux cas (m'endormir, me rendormir), quatre idées,
  relaxation guidée, règle des 20 minutes, « Ma recette pour me rendormir », « Pour mieux dormir les prochains
  soirs », petit mot du soir facultatif (hors heures calmes), raccourci sur l'icône. Sans médicament ni diagnostic.
- Points : mesure du jour +2, symptôme noté du jour +2, rendez-vous préparé +5 / honoré +10, traitement racheté +5,
  cadeau-surprise après 7 jours de suite (+25), trois défis de la semaine en plus. Jamais retirés ; rien pour les
  prises « si besoin », le cycle ou les siestes. « Malus » supprimé.
- Boutique : souhait de la semaine avec barre de progression, et quatre objets cosy (bonnet de Noël, plaid, tasse de
  tisane, lanterne).
- Correctif : le choix des défis de la semaine reste varié quel que soit le nombre de défis possibles.
- Pas encore : un point pour une ordonnance renouvelée (l'appli n'a pas d'action « renouvelée » à récompenser).

### 1.23.0 — des heures différentes selon les jours

- Chaque heure de prise d'un traitement a ses propres jours (10:00 en semaine et 12:00 le week-end, 10:00
  sauf le mercredi, seulement lundi et vendredi…). Rappels, accueil, montre, stock, statistiques et rapport
  pour le médecin suivent ; changer les jours d'une heure ne réécrit pas le passé (testé). Les traitements
  existants ne changent pas. Montre : rien à réinstaller, elle suit ce que le téléphone lui envoie.

### 1.22.2

- Chaque sensation de « Ce que je ressens » a maintenant 4 conseils pour la faire passer (3 affichés, le 4e
  sous « Plus d'idées »), et chaque symptôme du suivi a au moins 4 conseils.
- Rapport PDF pour le médecin : la partie « Profil » ajoute les conditions suivies dans l'appli (« Ce qui
  m'accompagne ») quand le suivi est activé. Les symptômes notés depuis « Ce que je ressens » y figuraient déjà,
  puisqu'ils sont ajoutés au suivi des symptômes.

### 1.22.1

- L'écran « Ça ne va pas » n'a plus la carte « Gorge nouée ? » : ses conseils (mâchoire, épaules, petites
  gorgées d'eau, une main sur la gorge) sont dans « Ce que je ressens » › Moral bas › « Gorge nouée, envie de
  pleurer ».

### 1.22.0 — essayer rapporte des points, écran plus léger

- « Ce que je ressens » et les conseils d'un symptôme : un petit « ✓ J'ai essayé » par carte, qui rapporte
  quelques points (5, trois petites victoires par jour au plus, partagées avec les missions). Jamais retirés,
  rien ne montre ce qui n'a pas été essayé.
- Écran allégé : trois cartes d'abord (une ouverte à la fois), deux idées par carte et « Plus d'idées ».

### 1.21.0 — « Ce que je ressens »

- Dans « Ça ne va pas » : un guide des signes de l'anxiété, de l'angoisse et du moral bas, dans le corps et dans
  la tête (poids dans la poitrine, fatigue extrême, mal à se lever, envie de rien faire, poitrine serrée, cœur qui
  bat vite…). Gestes à essayer tout de suite, pourquoi ça arrive, quand en parler (15, 3114), boutons vers les
  outils, et « Les noter dans mes symptômes ». Hors ligne, sans diagnostic. Contenu à faire relire par un·e
  professionnel·le de santé.

### 1.20.0 (téléphone) · 1.15.0 (montre) — widget, récap, montre

- Widget « Comment je me sens » : cinq visages pour noter l'humeur d'un geste, raccourcis « Ça ne va pas » et
  « Un symptôme ».
- Récap de la semaine : cartes « Tes symptômes » et « Tes petites victoires », mot du compagnon adapté.
- Montre 1.15.0 : « 🌡️ Symptômes » et « 💛 Journée douce » (visibles seulement si activés sur le téléphone).
  Le protocole phone ↔ montre garde ses anciens champs : un téléphone plus ancien ou une montre plus
  ancienne fonctionnent toujours (testé). Installer la montre après le téléphone : voir plus bas.
- Aucune permission ajoutée, ni sur le téléphone ni sur la montre.

### 1.19.0 — rendez-vous, journal relié aux symptômes, heures calmes

- « Préparer mon rendez-vous » : questions à l'avance + résumé des 30 derniers jours (copier, partager,
  ou rapport PDF). Rapport PDF : nouvelle partie « Symptômes suivis » et cycle plus détaillé.
- Journal et symptômes reliés : la force des symptômes suivis se note aussi depuis le journal d'un jour, un
  symptôme coché au journal est rappelé dans Suivi › Symptômes, « Ma journée » les montre.
- Accueil simple / accueil complet en un geste (Paramètres › Mon accueil).
- Heures calmes : rappels doux (eau, stock, rituels, récap, « bien dormi ? ») retenus la nuit ; les prises,
  rendez-vous et minuteurs ne bougent jamais.
- Raccourcis sur l'icône de l'appli (appui long).
- Sauvegardes anciennes : chargées sans rien changer (champs ajoutés avec des valeurs par défaut, testé).

### 1.18.1 — mode sombre mieux accordé

- Mode sombre : les couleurs d'accentuation « générées » (Forêt, Ciel, Indigo, Prune, Cerise, Mandarine,
  Tournesol, Lagon, Ardoise, Cacao, Bonbon, Olive et la couleur libre) étaient trop vives, presque
  fluo : elles sont maintenant des pastels doux, comme Menthe ou Océan.
- Les gris du fond penchent désormais vers la teinte de l'accent (au lieu de rester verdâtres pour
  tous), et la troisième couleur n'est plus un violet fixe mais une voisine de l'accent.
  Menthe, la couleur d'origine, ne change pas. Le mode clair non plus.

### 1.18.0 — les statistiques du cycle

- Nouvel onglet « 🩸 Cycle » dans les statistiques (si le cycle est activé) : durée moyenne et écart entre
  les cycles, durée des règles, courbe des cycles, flux, symptômes fréquents, moral et forme par phase,
  protections et médicaments, et ce que l'appli remarque (moral plus bas ou symptôme plus fort dans une
  phase). Les cycles hors de 21 à 35 jours, répétés, invitent à en parler à un médecin. Le cycle en cours
  et le cycle moyen figurent aussi dans la vue d'ensemble.
- Calculs sur le téléphone, aucune permission ajoutée.

### 1.17.0 — des statistiques par sujet

- Statistiques en sous-onglets : Vue d'ensemble, Traitements, Sommeil, Symptômes (si activés), Bien-être.
  Même période (7, 30, 90 jours) pour tous. Nouveau : statistiques de chaque symptôme (force, jours,
  comparaison avec avant, courbe), onglet Sommeil (durée nuit par nuit, siestes), moral au fil du temps,
  petites victoires. Les liens symptômes / sommeil restent des observations, jamais un diagnostic.
- Aucune permission ajoutée, tout reste sur le téléphone.

### 1.16.0 — journée douce, symptômes, onglets en cartes

- Chaque onglet s'ouvre sur une page de cartes aérées avec un aperçu en direct. Onglets : Accueil,
  Soins, Suivi, **Mieux-être** (nouveau) et **Moi** (Bilan et Compagnon réunis). « Mes cartes »
  (Paramètres, ou en bas de chaque page) masque ce qu'on n'utilise pas ; rien n'est supprimé.
- Nouveau, facultatif et masqué par défaut : « Ce qui m'accompagne » (conditions, symptômes à suivre,
  missions perso), suivi des symptômes (1 à 5) avec conseils doux et quand consulter, « Journée
  douce » (missions selon l'énergie, découpage de tâches en étapes, chrono de 5 minutes), carte
  d'accueil les jours lourds, entrées dans « + Noter » et dans « Ça ne va pas ».
- Points : gagnés seulement, jamais retirés ; trois petites victoires payent par jour ; aucun effet sur
  les séries. Tout hors ligne, aucune permission ajoutée.
- Migration : une sauvegarde ancienne se charge avec tout désactivé (testé).
- Le contenu de santé (fiches, conseils) est à faire relire par un·e professionnel·le avant diffusion large.

### 1.15.1

- La carte de santé du compagnon (nom, barre de santé, stade) passe en haut à droite de
  l'illustration et devient plus petite, pour laisser voir la fenêtre de la chambre.

### 1.15.0 — saisons et fêtes

- Le monde du compagnon change avec l'année : feuilles qui tombent à l'automne, neige l'hiver,
  pétales au printemps, lumière dorée et lucioles l'été, par-dessus le fond et l'heure (dans la
  chambre, on voit la saison par la fenêtre). Sur le widget et sur la montre aussi (l'image du
  compagnon est la même).
- Une phrase du jour sur trois suit la saison ; une très légère teinte de saison sur les fonds de
  l'appli (jamais la couleur d'accent, contraste du texte testé).
- Fêtes (à cocher) : Nouvel An, Saint-Valentin, Pâques, Halloween, Noël, anniversaire du compagnon
  (le premier jour d'utilisation) et le tien (date facultative, jour et mois seulement). Petit
  décor, et le compagnon te souhaite la fête. Pas de fête des mères ni des pères.
- Jamais de décor ni de vœux de fête les jours où tu notes une humeur « très mal ».
- Paramètres › Personnaliser › « Saisons et fêtes » : interrupteur général, teinte, hémisphère sud,
  choix des fêtes, date d'anniversaire.

### 1.14.0 — « Ça ne va pas »

- Un écran de soutien pour les moments très difficiles, sans points ni fête, accessible en deux
  gestes : petit cœur en haut de l'accueil (masquable), « 🤗 Ça ne va pas » dans « + Noter », et
  une proposition douce quand on note l'humeur « très mal » (désactivable).
- Dedans : **le 3114** en haut (appel en un geste, jour et nuit, gratuit) puis le 15, le 112 et
  le numéro de son médecin ou psy ; **Respirer** (cercle guidé, expiration plus longue, trois
  rythmes, vibration douce facultative) ; **Me poser** (5-4-3-2-1) ; **Vider ma tête** (écrire sans
  filtre, rien n'est gardé si on ne le demande pas) ; **Ma boîte à réconfort** (un message à soi, ce
  qui fait du bien) ; **Mon plan** (signes, ce qui aide, qui appeler, ce qui compte) ; « Gorge
  nouée ? » (mâchoire, épaules, eau) ; jusqu'à trois personnes de confiance avec appel et message
  tout prêt ; « Comment tu te sens ? » et « Me redemander dans 2 h » (une notification douce).
- Les appels ouvrent le numéroteur avec le numéro prêt : rien n'est composé sans appui sur
  « appeler ». Aucun accès Internet, tout reste sur le téléphone (permission ajoutée : VIBRATE).
- Le compagnon ne parle plus de séries ni de points les jours d'humeur « très mal » : juste de
  la compagnie. « Gorge nouée » ajouté aux symptômes du journal.
- Réglages : Paramètres › Soutien (personnes de confiance, médecin ou psy, cœur, proposition,
  vibrations).
- Montre : « 🤗 Ça ne va pas » : cercle de respiration lent avec un petit tic au poignet, et le 3114.
- Les emojis récents (🫁, 🫂, 🛟) sont remplacés par des plus anciens, lisibles sur tous les téléphones.

### 1.13.0 — les siestes

- Suivi › Sommeil : « 😴 Je m'endors » (chronomètre) ou « Noter une sieste ». Le chronomètre
  reste visible sur la page Sommeil et sur l'accueil ; « Je me réveille » note la sieste avec la
  durée écoulée (un minuteur oublié des heures demande de corriger la durée, une pression de
  quelques secondes ne note rien).
- Écran de saisie court : durée (− / +, raccourcis 15 min à 2 h), début, « Et après ? »
  (en forme / pareil / dans le brouillard) ; jour et note repliés. Jusqu'à 4 h, au-delà on propose
  de noter une nuit.
- Les siestes sont **comptées à part** : les chiffres de la nuit (moyenne, réveils, efficacité,
  séries, badges, défis) ne changent jamais. Ils s'ajoutent : carte « Siestes » (nombre, durée
  moyenne, total), « Nuit + siestes : … par jour », liste « Voir mes siestes », la sieste du jour
  sous la nuit, « +… de sieste » sur la nuit du jour.
- Paramètres › Sommeil : « Compter les siestes dans mon objectif » (activé) ; il ne touche que
  l'objectif.
- Aussi dans : bouton « + Noter » (« Une sieste », « Terminer ma sieste »), Ma journée, rapport
  pour le médecin, compagnon (un mot après une sieste, plus de « une petite sieste ? » ce jour-là).
- Aucun point, badge, défi ni rappel pour les siestes.
- Montre : « 😴 Sieste » (chronomètre « Je m'endors » / « Je me réveille », ou une sieste qui vient
  de finir : 20 min, 30 min, 45 min, 1 h).

### 1.12.0

- Montre : « 💨 Noter ma saturation » (70 à 100 %, boutons − et +). La valeur arrive dans
  Suivi › Mesures du téléphone (« Depuis la montre »), le suivi de la saturation s'active tout
  seul, et la montre affiche la dernière valeur. Message doux si elle est sous 95 % (comme sur
  le téléphone). La montre ne la **mesure pas** elle-même : ni Android ni Health Services
  (1.1.0) n'ouvrent le capteur de saturation aux applis tierces ; la valeur se lit sur un
  oxymètre ou dans l'appli santé de la montre.

### 1.11.5

- Sommeil : avec une couleur d'appli violette (ou toute couleur proche de la seconde teinte du
  thème), les phases d'éveil se confondaient avec le sommeil. La couleur d'éveil est maintenant
  choisie pour toujours bien trancher sur celle du sommeil (ambre, orange, bleu clair… selon
  l'accent), et un fin liseré sépare chaque éveil du sommeil autour. Un test vérifie le contraste
  pour toutes les couleurs proposées et des couleurs libres claires et sombres.

### 1.11.4

- Accueil : le compagnon passe juste sous la série et la phrase du jour, puis viennent les
  alertes (« Pense à racheter »…) et la prochaine prise. L'ordre déjà enregistré est mis à jour
  une seule fois (le reste de ton ordre est gardé) ; Paramètres › Mon accueil permet toujours de
  tout réorganiser.

### 1.11.3

- Écran de la série : le titre (« Ça continue ! »…) était noir sur le fond sombre du thème
  sombre, donc presque invisible. Il est maintenant clair, plus grand et en gras, comme le texte
  qui l'accompagne ; le test vérifie son contraste dans les conditions de l'appli.

### 1.11.2

- Série quotidienne : le jour change à **4 h du matin** (avant, à minuit). Ouvrir l'appli à 1 h
  ne compte plus le nouveau jour et ne gâche plus l'écran de la série du matin : il s'affiche à
  la première ouverture à partir de 4 h. Seule la série est concernée (prises, journal, eau…
  restent sur la journée normale).

### 1.11.1

- Écran de la série : conservé côté appli jusqu'à ce qu'on le ferme (plus de risque de le perdre
  si l'appli n'écoutait pas encore au moment de l'ouverture ou si l'écran pivote), et les autres
  messages envoyés trop tôt (badges…) attendent aussi leur tour.
- Personnaliser › « 🔥 Revoir l'animation de la série » : revoir l'écran à la demande, sans rien
  compter ni gagner.

### 1.11.0 — compagnon Wear OS

- Nouvelle appli montre (`medipote-wear`, même identifiant et même signature que le téléphone) :
  rappels qui vibrent au poignet, validation des prises, eau, « si besoin », protection, pouls.
- Téléphone : envoi de l'état à la montre, réception des actions (enregistrées à l'heure du
  geste), section « Montre » dans les Paramètres, rappels gardés sur le téléphone quand la
  montre sonne elle-même. Dépendance ajoutée : `play-services-wearable` (toujours aucune
  permission Internet).
- Correctif : le rappel de relance (« pas encore pris ») était programmé à l'heure de la prise
  au lieu de 30 minutes après.

#### Construire et installer la montre

```bash
./gradlew :medipote-wear:testDebugUnitTest :medipote-wear:lintRelease
./gradlew :medipote-wear:assembleRelease   # medipote-wear/build/outputs/apk/release/medipote-wear-release.apk
./gradlew :medipote-wear:bundleRelease     # AAB à joindre à la même fiche Play Store (format « Wear OS »)
```

Hors Play Store, l'APK s'installe sur la montre par ADB sans fil :

1. Sur la montre : Paramètres › Système › À propos › Versions, toucher 7 fois « Numéro de
   build » ; puis Paramètres › Options pour les développeurs › « Débogage ADB » et « Débogage
   sans fil » (montre et ordinateur sur le même Wi-Fi). « Associer un appareil » affiche une
   adresse et un code.
2. Sur l'ordinateur : `adb pair ADRESSE:PORT` (saisir le code), puis `adb connect ADRESSE:PORT`
   (le port affiché sur l'écran « Débogage sans fil »), puis
   `adb install MediPote-Montre-1.11.0.apk`.
3. Mettre à jour l'appli du téléphone (1.11.0 ou plus), ouvrir MédiPote sur la montre et
   accepter les notifications : la montre se relie toute seule (Paramètres › Montre sur le
   téléphone affiche « Montre reliée »).

Sans ordinateur, des applis comme « Bugjaeger » (sur le téléphone) font la même chose.
Les deux applis doivent être signées avec la même clé, sinon elles ne se parlent pas.

### 1.10.0

- Sous-onglets : un emoji avec un petit mot dessous ; nouveaux emojis 🔁 Pilule, 🩸 Cycle,
  📋 Par jour, 📆 Année. Le jardin et les fleurs sont retirés.
- Traitements : cartes compactes (nom, horaires, stock seulement s'il est bas), détail au toucher,
  crayon pour modifier ; « Noter » toujours visible pour les médicaments si besoin.
- Journal : historique en lignes (date et visages), détail au toucher.
- Sommeil : dernière nuit, moyennes, ressenti et graphique d'abord ; « Plus de détails » et
  « Voir mes nuits précédentes » repliés.
- Cycle : cartes protection et médicaments en haut pendant les règles, en bas sinon.
- Badges : collection gagnée d'abord, les badges à débloquer repliés (les plus proches d'abord).
- Couleur vive réservée aux boutons d'action, plus d'espace entre les blocs.

### 1.9.0

- Eau : chaque verre rapporte des points même après l'objectif, jusqu'au double de l'objectif.
- Question du jour retirée (accueil, journal, rituel du soir) ; le badge « Belles pensées » et
  le défi correspondant comptent désormais les notes du journal.
- Phrase du jour : une petite phrase douce ou motivante, différente chaque jour, en haut de
  l'accueil (bloc masquable dans Mon accueil). Remplace la phrase personnelle des paramètres.
- Le fond du compagnon suit l'heure : aube (6–8 h), jour (8–16 h), coucher de soleil
  (16–19 h), nuit (19–6 h) avec lune, étoiles et lucioles. Les autres fonds sont teintés.

### 1.8.0 — une appli plus aérée

- Bouton « + Noter » sur l'accueil : humeur, médicament si besoin, nuit, verre d'eau,
  protection, mesure, journal, rendez-vous, en deux gestes.
- Accueil : la prochaine prise en grand en haut (« Donner à … »), les prises faites repliées
  en une ligne, alertes dans des cartes calmes (couleur sur l'icône seulement), série, points,
  badges et défis sur une ligne.
- Chaque bloc s'affiche quand il sert : protection pendant les règles, rituel le matin et le
  soir, récap le dimanche soir et le lundi, humeur repliée une fois remplie, si besoin après
  une prise des dernières 24 h, eau si suivie, rendez-vous dans les 3 jours.
- Page « Mon accueil » (Paramètres) : afficher, masquer et ordonner chaque bloc.
- Explications repliées (« ⓘ À savoir », petits ⓘ, barème des points replié).
- Formulaires : l'essentiel d'abord, le reste sous « Plus d'options » (traitement, nuit,
  journal, rendez-vous, mesure) ; fiche du médicament repliée.

### 1.7.1

- La carte « médicaments pour les règles » ne montre plus tous les médicaments « si besoin »
  (un anxiolytique n'y a rien à faire) : seulement les antidouleurs courants et ceux qu'on
  choisit. Bouton ✕ pour retirer un médicament de la liste (il reste dans les traitements).
- « Autre médicament » : en choisir un parmi ses médicaments « si besoin », ou en créer un
  nouveau (nom avec suggestions du guide, dosage facultatif).

### 1.7.0

- Minuteur de protection périodique (serviette, serviette lavable, tampon, coupe, disque,
  culotte de règles) : rappel réglable par protection, durée maximale, notification avec
  « J'ai changé ✓ » et « J'ai retiré », rappel du risque de choc toxique pour les protections
  internes. Carte dans Suivi › Cycle et sur l'accueil tant qu'un minuteur tourne.
- Médicaments pendant les règles : « Noter » en deux gestes, motif « Règles douloureuses » et
  contexte « Règles » déjà remplis ; ajout rapide de paracétamol, ibuprofène, phloroglucinol.

### 1.6.0

- Navigation réorganisée en cinq espaces : Accueil, Soins (traitements, pilule, agenda,
  carnet), Suivi (journal, sommeil, mesures, cycle), Bilan (stats, jour par jour, année),
  Compagnon (boutique, badges et défis, jardin).
- Sous-onglets en emojis (plus jamais de mots coupés), nom de l'onglet ouvert sous le titre.
- Accueil plus aéré : plus d'espace entre les blocs, défis et jardin résumés en une ligne.

### 1.5.0

- Badges (21, dont 6 avec un objet exclusif dessiné), défis de la semaine, joker de série.
- Rituels du matin et du soir (avec rappels facultatifs), humeur en un geste, question du jour.
- Ma journée, année en pixels, récap de la semaine (notification le dimanche à 19 h), jardin.
- Le compagnon réagit à la nuit et au journal.
- Correctif : avec 5 onglets dans Suivi, les libellés étaient coupés (« Somme », « Mesure ») :
  la barre d'onglets défile désormais.

### 1.4.0

- Prises oubliées : historique des 14 derniers jours, « Je l'ai pris » avec l'heure réelle,
  « Annuler » pour une prise notée par erreur ; bandeau le lendemain.
- Personnalisation : 18 couleurs + couleur libre (tons générés avec contraste vérifié, testé
  pour chaque couleur), fond teinté, noir pur, police des titres, taille du texte, coins,
  emoji, phrase du jour, ordre et affichage des blocs de l'accueil, animations.
- Animation de la série quotidienne à la première ouverture du jour.
- L'IMC n'est plus calculé ni affiché nulle part (profil, mesures, rapport).

### 1.3.1

- Sommeil : la nuit se note aussi « reposante » et « agréable » (en plus de « bonne »), d'un
  visage sur 5 ; moyennes, analyses et rapport PDF.

### 1.3.0

- Mesures de santé (tension, pouls, glycémie, poids, température, saturation), chaque type
  affiché ou non selon les paramètres ; repères indicatifs, courbes, statistiques.
- Sauvegarde et restauration (fichier `.medipote`, mot de passe facultatif, AES-256-GCM +
  PBKDF2), sauvegarde automatique hebdomadaire dans un dossier choisi.
- Boutons « Pris ✓ », « +10 min », « +30 min » dans les rappels ; « J'ai bu un verre ».
- Rapport PDF pour le médecin.
- Verrouillage par empreinte, visage ou code du téléphone (androidx.biometric ;
  androidx.fragment épinglé en 1.8.9 car biometric 1.1.0 tire fragment 1.2.5, dont la
  FragmentActivity refuse les codes de requête des API actuelles : le test d'intégration
  plantait au lancement d'un sélecteur).
- Ordonnances : date de validité et rappel de renouvellement.
- Posologie : tous les N jours, pendant N jours, paliers de dose.
- Compagnon qui grandit avec les prises à l'heure ; widget Sommeil.
- Correctif : le bandeau de stock de l'accueil affichait « null j » pour un médicament
  « si besoin ».

### 1.2.2

- À l'heure = de 30 min avant à 30 min après l'heure prévue (avant : de 1 h avant à 30 min
  après). « Donner » apparaît 30 min avant ; plus tôt, « Déjà pris ? ».
- Notifications en pop-up avec son et vibration pour tous les rappels : nouveaux canaux de
  priorité haute (Android interdit de relever la priorité d'un canal existant, les anciens sont
  supprimés), contenu masqué sur l'écran verrouillé, alerte si un canal est devenu discret.

### 1.2.1

- Changer l'heure d'une prise ne la fait plus redonner : les prises déjà données (aujourd'hui
  et les jours passés) suivent leur nouvelle heure, et l'historique ne montre pas d'oubli.
- Une heure de prise ajoutée à un traitement n'est due qu'à partir de son ajout (pas
  d'oublis rétroactifs, le compagnon n'est pas affaibli).

### 1.2.0

- Suivi du sommeil : coucher, endormissement, réveils dans la nuit (heure, durée, cause),
  réveil, qualité, habitudes ; frise de la nuit, statistiques et analyses, rappel du matin
  facultatif, onglet Suivi › Sommeil et résumé dans Stats.
- Correctif : la notification de stock bas affichait « (null j) » pour un médicament
  « si besoin » ; elle indique maintenant la quantité restante.

### 1.1.0

- Médicaments « si besoin » : saisie des prises (motif, contexte, intensité, effet), limites
  avec avertissement, rappel « est-ce que ça a fait effet ? » une heure après, statistiques dédiées.
- Statistiques refaites : période 7/30/90 j, comparaison, écart moyen, analyses, évolution sur
  12 semaines, calendrier, par moment, par jour de la semaine, bien-être et hydratation.
- Données : champs ajoutés avec valeurs par défaut, les données des versions précédentes se
  relisent sans migration.

### Vérifications faites sur l'APK release

- Signature v2 valide (`apksigner verify`), application non débogable.
- Aucune permission Internet : l'app ne peut rien envoyer.
- Permissions : uniquement notifications, alarmes exactes, redémarrage et `WAKE_LOCK`
  (WorkManager). `ACCESS_NETWORK_STATE` et `FOREGROUND_SERVICE`, ajoutées par
  WorkManager mais inutiles, sont retirées.
- R8 conserve les sérialiseurs des données, l'activité, les récepteurs, les widgets,
  leurs actions et le constructeur du ViewModel (instanciés par réflexion).

- Le dex de l'APK, reconverti en bytecode Java (dex2jar), passe les initialiseurs de démarrage
  sous Robolectric : c'est ce test qui a reproduit le plantage des 1.0.0/1.0.1.
- Le code release (R8 rejoué avec la configuration exacte du build, en sortie bytecode Java)
  passe les initialiseurs puis affiche l'écran d'accueil avec Android 14, 15 et 16.

Ce qui n'a pas pu être fait ici faute d'émulateur : lancer l'APK lui-même sur un appareil.
À tester avant publication : premier lancement, ajout d'un traitement, rappel reçu,
widget posé, redémarrage du téléphone (les rappels doivent revenir).

## Rapport d'erreur

Si l'app plante, le rapport (modèle, version d'Android, détail de l'erreur) est gardé sur le
téléphone ; au lancement suivant, une boîte de dialogue propose de le partager (SMS, e-mail…).
Rien n'est envoyé automatiquement : l'app n'a pas accès à Internet. Pour lire les noms de
classes du rapport : `retrace` du SDK avec le `mapping.txt` de la version concernée.

## Si l'app ne s'installe pas ou ne s'ouvre pas

- « Application non installée » / conflit de package : désinstaller d'abord toute version
  précédente signée avec une autre clé (les APK de test d'avant la 1.0.0).
- Samsung : **Paramètres → Sécurité et confidentialité → Auto Blocker** bloque les
  installations hors Play Store ; le désactiver le temps de l'installation.
- Play Protect peut avertir pour une app installée hors Play Store : « Plus de détails →
  Installer quand même ».
- Installer le fichier **.apk** ; le fichier .aab est réservé au Play Store et ne s'ouvre pas
  sur un téléphone.

## Installer à la place de la version de test

L'APK release est signé avec une autre clé que les APK de test envoyés jusqu'ici :
Android refuse de l'installer par-dessus. **Désinstalle d'abord l'ancienne version**
(les données de test seront effacées). Les futures versions de test s'appellent
« MédiPote (debug) » et s'installent à côté de la vraie application.

## Avant de publier sur le Play Store

1. **Politique de confidentialité** : obligatoire pour une app qui traite des données
   de santé. Un texte prêt à l'emploi est dans [PRIVACY.md](PRIVACY.md) ; il faut
   l'héberger à une adresse publique et renseigner cette adresse dans la console.
2. **Sécurité des données** (Data safety) : aucune donnée collectée ni partagée, tout
   reste sur l'appareil ; aucune donnée chiffrée en transit car rien n'est envoyé ;
   l'utilisateur peut tout effacer (Paramètres → Effacer toutes les données).
3. **Déclaration « Applications de santé »** : à remplir (suivi de médicaments, suivi
   du cycle, carnet de santé). MédiPote n'est pas un dispositif médical : ne pas
   présenter l'app comme établissant un diagnostic ou se substituant à un médecin.
4. **Alarmes exactes** : `USE_EXACT_ALARM` est réservée par Google Play aux réveils
   et calendriers. MédiPote a un agenda de rendez-vous et des rappels à heure fixe,
   mais la demande peut être refusée. Solution de repli : retirer la ligne
   `USE_EXACT_ALARM` du manifeste et retirer `android:maxSdkVersion="32"` de
   `SCHEDULE_EXACT_ALARM` ; l'utilisateur accorde alors lui-même la permission
   (raccourci déjà présent dans Paramètres → Rappels), sinon les rappels arrivent
   dans une fenêtre de 10 minutes.
5. **Public cible et classification du contenu** : adultes ; questionnaire IARC à remplir.
6. **Version cible** : l'app cible Android 16 (API 36), ce qu'exige actuellement le Play
   Store. Android 17 (API 37) sert à la compilation ; passer la cible à 37 après
   avoir testé sur un appareil Android 17.

## Fiche Play Store (brouillon)

**Titre** : MédiPote – rappels médicaments

**Description courte** (80 caractères max.) :
Tes traitements à l'heure, avec un petit compagnon à soigner. Simple et privé.

**Description** :

Ne plus oublier ses médicaments, en s'amusant.

MédiPote te rappelle chaque prise, et ton compagnon compte sur toi : donne-lui ses
médicaments à l'heure, il est en pleine forme ; oublie-les, il tombe malade.

• Guide intégré de 130 médicaments courants, posologie, stock et rachat
• Rappels à l'heure, relance en cas d'oubli
• Pilule contraceptive avec plaquette et semaines de pause
• Suivi du cycle en 4 phases, symptômes et journal de santé
• Rendez-vous médicaux avec rappels, carnet de santé (ordonnances, analyses)
• Hydratation, points, séries, boutique d'accessoires pour ton compagnon
• Widgets d'écran d'accueil, thème clair ou sombre, 6 couleurs

Tes données restent sur ton téléphone : pas de compte, pas de publicité, rien n'est
envoyé sur Internet.

MédiPote est un aide-mémoire et ne remplace pas l'avis d'un médecin ou d'un pharmacien.

### 1.58.0 — noter les phases du sommeil à la main ou depuis une capture

- dans le formulaire d'une nuit : durées de sommeil léger, profond et paradoxal (`SleepNight.phaseTotals`), barre proportionnelle dans l'écran de la nuit ;
- bouton « Lire une capture d'écran » : lecture du texte de l'image sur le téléphone (ML Kit via Google Play services, version non intégrée : APK de 6,7 Mo au lieu de 49 Mo),
  puis analyse tolérante par `PhaseText.parse` ; les durées lues sont à vérifier avant d'enregistrer.

### 1.58.1 — lecture de capture : modèle de lecture et messages d'erreur utiles

- avant la lecture, demande à Google Play services de télécharger son modèle (`ModuleInstall`), et le déclare à l'installation
  (`com.google.mlkit.vision.DEPENDENCIES` = `ocr`) ; l'appli n'a toujours pas la permission Internet, c'est Play services qui télécharge ;
- en cas d'échec le message donne la cause ; si aucune phase n'est reconnue, il affiche le texte lu sur l'image, pour pouvoir ajuster l'analyse ;
- non testé sur appareil.

### 1.59.0 — phases du sommeil bien visibles, statistiques, conseils et mises en garde

- trois couleurs nettement différentes (indigo foncé = profond, bleu clair = léger, rose-violet = paradoxal), variantes pour le thème clair et sombre,
  légende avec nom et durée sous chaque barre, mêmes couleurs dans le formulaire d'une nuit ;
- nouvelle carte « Phases du sommeil » (écran Sommeil et Statistiques) : moyenne par nuit sur 7 et sur 30 jours (durée, part en %, position par rapport au repère d'un adulte :
  profond 13–23 %, paradoxal 20–25 %, léger 45–55 %), graphique nuit par nuit (phases empilées), meilleure et moins bonne nuit de sommeil profond ;
- carte « ce qu'on remarque » (`SleepPhases.insights`) : notes douces tant qu'il y a moins de 5 nuits ou un écart léger ; mises en garde directes quand c'est durable (au moins 5 nuits) :
  très peu de sommeil profond ou paradoxal, moins de 6 h de sommeil en moyenne, baisse nette par rapport à la période d'avant, avec le rappel qu'une montre estime les phases et que ce n'est pas un diagnostic,
  et l'invitation à en parler à un médecin si ça dure ; liens avec les étiquettes de la nuit (alcool, écrans) ;
- non testé sur appareil.

### 1.60.0 — rangement : le sommeil en quatre pages, les alertes de l'accueil repliées

- l'écran Sommeil, qui empilait une douzaine de cartes, est découpé en quatre pages courtes avec un sélecteur en haut : **Nuit** (nuit difficile, ma soirée, dernière nuit, siestes),
  **Chiffres** (7/30/90 jours, durée, détails repliés, nuits précédentes), **Phases** (couleurs, moyennes 7 et 30 jours, remarques), **Conseils** (ce qu'on remarque, pour mieux dormir) ;
  rien n'est supprimé, la page revient en haut à chaque changement ;
- accueil : les alertes sous le compagnon sont classées par importance (notifications bloquées, avis médical, prises non notées, stock, ordonnances, puis le reste) ;
  les trois premières restent visibles, les autres sont derrière « Voir les N autres alertes » ;
- l'« Accueil du moment » (Personnaliser l'accueil) et l'« Accueil simple » existent déjà pour alléger encore l'accueil ; aucun réglage n'est modifié.

### 1.61.0 — tout le pouls de la montre, pas une moyenne par heure

- chaque mesure de pouls partagée par la montre dans Health Connect est reprise, une par minute au plus (moyenne des mesures d'une même minute) ; auparavant : une moyenne par heure ;
- au premier import après la mise à jour, la semaine est relue entière et les moyennes horaires de 1.56.2 sont remplacées par le détail minute par minute ;
- pour ne pas faire grossir les données sans fin, le détail est gardé 14 jours ; au-delà, chaque heure est résumée par sa moyenne ;
- un pouls lu par la montre toute la journée (effort, sommeil) n'est plus jugé comme un pouls « au repos » : pas de repère ni d'alerte « pouls inhabituel » à partir de lui, seulement pour un pouls que tu as pris toi-même ;
- les graphiques (écran de la mesure, rapport pour le médecin) résument à une moyenne par heure quand il y a plus de 300 points ; moyennes, minimum et maximum utilisent tout le détail ;
- l'ajout des mesures importées se fait en une passe (des milliers de mesures ne ralentissent plus l'import) ; non testé sur appareil.

### 1.62.0 — noter ou corriger une nuit quelques jours plus tard

- page Sommeil › Nuit : carte « Les derniers jours » (les 7 jours précédents, une ligne chacun) : la durée de la nuit notée (toucher pour la corriger) ou « pas encore notée » (toucher pour la noter maintenant) ;
- dans le formulaire d'une nuit, le jour du réveil se choisit librement dans le passé ; si ce jour a déjà une nuit, un bouton « Ouvrir la nuit déjà notée ce jour-là » permet de la corriger au lieu de la remplacer sans le voir ;
- les nuits plus anciennes se corrigent depuis Chiffres › « Voir mes nuits précédentes » ; les siestes ont déjà leur choix du jour ;
- le bonus de points reste réservé à la nuit notée le jour même.

### 1.63.0 — retour à une mesure de pouls moyennée par heure

- le pouls de la montre est de nouveau repris à raison d'une mesure par heure (la moyenne de l'heure), comme avant la 1.61 ;
- au premier import après la mise à jour, la semaine est relue, et les mesures minute par minute enregistrées par la 1.61 (quel que soit leur âge) sont remplacées par la moyenne de leur heure ; rien de ce que tu as saisi toi-même n'est touché ;
- une heure relue plus tard avec davantage de mesures reçoit sa nouvelle moyenne (l'heure en cours n'est plus figée sur sa première lecture) ;
- conservé de la 1.61 : le pouls lu par la montre n'est pas jugé comme un pouls « au repos » et ne déclenche pas l'alerte « pouls inhabituel » ; les graphiques longs sont résumés par heure.

### 1.64.0 — réveils de la nuit précis : heure du réveil et heure du recouchage

- chaque réveil de la nuit se note avec l'heure exacte à laquelle on s'est réveillé·e et l'heure exacte à laquelle on s'est recouché·e (sélecteur d'heure à la minute) ;
- la durée de l'éveil en découle (même au-delà de minuit) et peut être ajustée d'une minute avec − et + ; avant : des durées par paliers (5, 10, 15, 20, 30, 45 min…) ;
- le format enregistré ne change pas (heure du réveil + durée) : les nuits déjà notées et la sauvegarde restent lisibles ;
- déplacer l'heure du réveil déplace tout l'éveil (la durée est conservée).

### 1.65.0 — Respirer : plusieurs façons de respirer, avec un cercle qui guide le rythme

- une vraie page « Respirer », par but : **me calmer** (soupir apaisant : deux inspirations puis une longue expiration ; apaisante 4-6), **me détendre** (cohérence cardiaque 5-5),
  **m'endormir** (souffle qui s'allonge 4-8 ; 4-7-8), **me concentrer** (carrée 4-4-4-4), **douleur ou nausée** (respiration du ventre), **souffle court** (lèvres pincées) ;
- chaque façon : le rythme, comment la faire, la durée (1, 3, 5 ou 10 minutes), puis « Commencer » ;
- la séance : un cercle qui se gonfle et se vide au rythme (mouvement adouci), le nom de la phase et les secondes, un anneau pour le temps restant, vibration douce à chaque phase et à la fin,
  écran qui reste allumé ; pour le sommeil : écran sombre et tamisé ; si les animations du téléphone sont coupées, le cercle ne bouge pas et les mots et les secondes portent le rythme ;
- à la fin : « comment te sens-tu ? » (plus calme, pareil, pas encore) avec un mot doux, sans score ni série ; « Ça ne va pas : de l'aide » si ça ne passe pas ;
- précautions : les rythmes avec une pause poumons pleins ou vides rappellent qu'ils sont déconseillés en cas de grossesse, de maladie du cœur ou des poumons (avec une version sans pause) ;
  « lèvres pincées » dit d'appeler le 15 si l'essoufflement est nouveau ou fort ; ce ne sont pas des soins ;
- accès : bouton « Respirer un moment » sur l'accueil (toujours là, même en Accueil simple et du moment), « Respirer » dans le bouton « + », Suivi › Esprit › Respirer, et la recherche ;
  « Ça ne va pas » et « Nuit difficile » lancent directement la séance (apaisante, ou souffle qui s'allonge pour la nuit) ;
- l'ancien écran « Respirer » de « Ça ne va pas » est remplacé par celui-ci ; non testé sur appareil (vibrations et rythme à juger à la main).

### 1.65.1 — Scanner de boîtes de médicaments

- le lecteur de codes de Google (qui tourne dans les services Google Play) est maintenant demandé au téléphone dès l'installation et vérifié avant chaque scan ; s'il manque, l'appli le fait télécharger (une connexion est nécessaire une seule fois) ;
- si le scan échoue, l'appli dit pourquoi (lecteur pas encore installé, appareil photo occupé…) au lieu d'un message vague ;
- le lecteur accepte aussi les codes à barres 128 et QR, et lit la valeur affichée quand la valeur brute est vide ;
- non testé sur appareil.

Aussi dans cette version :

- **Soins** : le bouton « Ajouter » ne se superpose plus au bouton « + Noter » ; dans l'onglet Soins, « Ajouter un traitement » est un bouton en haut de la liste ;
- **Boutique du compagnon** : 11 nouveaux petits accessoires — chapeaux (jeune pousse, petit nuage), cou (ruban, chaîne de pâquerettes), visage (nez rosé, étoile sur le front),
  pieds (chaussons à nœud), dos (grand nœud), objets (petit coussin, bougie douce à la flamme qui vacille), effet (trèfles qui montent) ; de 60 à 180 points.
- **Rendez-vous** : à côté de « J'y suis allé·e », deux boutons — « Je n'y suis pas allé·e » (noté sans récompense, l'accueil ne redemande plus) et « J'ai décalé le rendez-vous » (ouvre le rendez-vous pour choisir la nouvelle date ; changer la date efface « allé·e » / « pas allé·e ») ; sur la page de préparation et sur « Après le rendez-vous ».

### 1.65.2 — lecture des captures du sommeil (liste « Stade de sommeil »)

- la capture est lue **ligne par ligne** : le nom (« Sommeil léger ») et sa durée (« 7h17min ») qui sont à la même hauteur sur l'écran sont remis ensemble, même si le lecteur de texte les sort en deux colonnes ;
  c'est le cas de la liste « Stade de sommeil » de Mobvoi Health (Éveillé, REM, léger, profond) ;
- l'écran du graphique (heures « 23:07 – 10:30 », total « 9 h 34 », légende sans durées) n'est plus pris pour une durée de phase : rien n'est inventé, et le message demande la capture de la liste ;
- si rien n'est reconnu, le message dit quelle capture choisir et montre le texte lu, ligne par ligne ;
- non testé sur appareil : la lecture réelle (Google Play services) n'a pas pu être essayée ici ; seuls l'analyse du texte et les lignes de ta capture ont été testées.

### 1.65.3 — le lecteur de captures et le scanner marchent enfin dans la version finale

- cause trouvée : l'optimiseur de l'appli (R8) supprimait la pièce « TextRegistrar » du lecteur de texte de Google, qui n'est citée que dans le manifeste ; au premier usage, le lecteur plantait avec une `NullPointerException` (« Impossible de lire cette image ») ;
  les pièces des lecteurs Google (ML Kit) sont maintenant protégées ;
- la lecture ligne par ligne de la 1.65.2 est conservée ; non testé sur appareil (vérifié seulement que la pièce est bien présente dans l'APK).

### 1.65.4 — le scanner de boîtes retrouve sa liste de médicaments

- cause du plantage « FileNotFoundException: cip.tsv.gz » : l'outil de fabrication de l'appli retire l'extension « .gz » des fichiers inclus, donc la liste des boîtes (nom d'après le code CIP) n'était pas trouvée dans la version finale ; elle s'appelle maintenant `cip.dat` (même contenu) ;
- si la liste ne se charge pas, un message s'affiche au lieu de fermer l'appli ;
- le scan lui-même (caméra, lecture du code) fonctionne : le plantage venait après la lecture ; non testé de bout en bout sur appareil.

### 1.66.0 — tous les médicaments vendus en France dans la recherche

- la plus grande base libre et à jour pour la France : la **Base de données publique des médicaments** (ANSM, HAS, UNCAM, Licence Ouverte 2.0) ; 12 221 médicaments commercialisés (les 19 534 boîtes du scanner en font partie), avec leurs substances actives ;
  les spécialités homéopathiques sont laissées de côté ; la base est dans l'appli (156 ko), rien n'est envoyé nulle part ;
- « Ajouter un traitement » : sous les résultats du guide, une liste « Tous les médicaments vendus en France » cherche par nom (« Clamoxyl ») ou par molécule (« amoxicilline »), sans accents ni majuscules, plusieurs mots possibles (« clamoxyl 500 ») ; au moins 3 lettres ;
- un médicament choisi dans cette liste ouvre l'éditeur avec son nom et son dosage (et les fiches du guide s'il y en a une) ;
- le guide intégré (132 fiches détaillées) reste la référence pour les conseils ; la liste complète donne seulement le nom, le dosage et la molécule ;
- à régénérer avec `python3 medipote/tools/build_medicine_index.py CIS_bdpm.txt CIS_CIP_bdpm.txt CIS_COMPO_bdpm.txt AAAA-MM` (fichiers du site de la base) ; non testé sur appareil.

### 1.66.1 — rangement : bouton « + », Soins, Agenda, Documents, Statistiques

- **le bouton « + Noter » n'est plus recouvert** : dans Soins, l'Agenda et les Documents, le bouton rond « Ajouter » / « Rendez-vous » est devenu un bouton en tête de liste (« Ajouter un traitement », « Ajouter un rendez-vous », « Ajouter un document ») ;
- **menu « + Noter »** : les lignes sont rangées en quatre blocs — *Corps et soins* (médicament si besoin, douleur, symptôme, mesure, protection, rendez-vous), *Sommeil et soirée*, *Boire et habitudes*, *Esprit et détente* (respirer, journée douce, journal) ; le haut (journée, humeur) ne change pas ;
- **Soins** : les traitements terminés sont repliés (« Voir les N traitements terminés ») ;
- **Agenda** : « À venir » d'abord, puis le calendrier ; les rendez-vous passés sont repliés ;
- **Statistiques › Vue d'ensemble** : « ce qui ressort » (les remarques) passe avant les tuiles de chiffres ;
- non testé sur appareil.

### 1.66.2 — phases du sommeil : plus de minutes comptées deux fois

- constat sur une nuit (coucher 5 h 34, réveil 12 h 58, 6 h 57 de sommeil) : les phases affichaient 1 h 11 + 7 h 34 + 1 h 24 = 10 h 09, plus que la nuit entière ;
- les durées « 6 h 57 de sommeil » et « au lit 7 h 24 » étaient justes (7 h 24 moins l'endormissement et les réveils) ; c'est le total des **phases** qui était gonflé : quand la montre écrit des phases qui se chevauchent (une phase par-dessus une autre, ou la même deux fois), chaque minute était comptée autant de fois ;
- maintenant chaque minute de la nuit n'est comptée qu'une fois (profond avant paradoxal, paradoxal avant léger quand deux phases se recouvrent) ;
- dans le formulaire d'une nuit, un message « À vérifier » apparaît si les phases (saisies, lues sur une capture ou importées) durent plus que la nuit ;
- les nuits déjà enregistrées se corrigent d'elles-mêmes à l'affichage ; non testé sur appareil.

### 1.66.3 — phases plus longues que la nuit : caler le coucher

- cas vu sur une nuit : l'application Mobvoi Health elle-même affiche « 05:34 – 12:58 » (7 h 24) mais 10 h 46 de sommeil (éveillé 37 min + REM 1 h 24 + léger 7 h 34 + profond 1 h 11) : ses propres durées ne tiennent pas dans la plage d'heures qu'elle indique ;
  MédiPote reprenait fidèlement ces durées (ce n'était pas un calcul faux de l'appli) ;
- quand les phases durent plus que la nuit, le message « À vérifier » propose un bouton « Si la montre a raison, caler le coucher vers HH:MM » (réveil moins les phases, l'endormissement et les réveils) ; à toi de décider : sans toucher au bouton, rien ne change ;
- non testé sur appareil.
