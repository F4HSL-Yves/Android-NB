Récepteur et émetteur BLU QO-100 bande étroite pour carte Tezuka (FishBall 7020, Pluto) et téléphone Android.

Mode d'emploi complet : https://github.com/F4HSL-Yves/Android-NB/blob/main/docs/mode-emploi.md

## Nouveautés de la v1.35

- **Émission moins granuleuse** : le micro du téléphone était compressé en Opus pleine bande (jusqu'à 20 kHz) à 24 kbit/s, ce qui rendait la voix un peu rugueuse sur l'air. Il est maintenant encodé en mode voix sur 16 kHz, au même débit : tous les bits servent à la parole. Rien à changer sur la carte.

## Nouveautés de la v1.34

- **Le pas de 10 kHz tient sur les petits écrans** : les rangées de boutons (Pas, Filtre, AGC…) sont un peu resserrées, le bouton « 10 kHz » n'est plus coupé sur les téléphones étroits.
- **Filtre, AGC et débit audio mémorisés** : ils sont gardés par l'appli et renvoyés à la carte à chaque connexion, comme le réducteur de bruit. Jusqu'ici ils revenaient aux valeurs par défaut quand la carte relançait le récepteur (après 2 minutes sans appli, par exemple).

## Nouveautés de la v1.33

- **Plus d'échec « install.sh a échoué (code 1) » lors d'une mise à jour** : quand QO-100 NB tournait déjà sur la carte, l'installation relançait le mode NB puis s'arrêtait en erreur si la publication de l'état sur MQTT échouait, alors que tout était en place. Ce n'est plus qu'un avertissement et l'installation se termine.
- **La cause d'un échec d'installation s'affiche** : l'appli montre maintenant les dernières lignes du script de la carte au lieu du seul code d'erreur, et install.sh dit clairement si la mémoire interne de la carte est pleine ou si la carte SD refuse l'écriture.

## Nouveautés de la v1.30

- **La carte ne reprend plus la réception après un arrêt DATV si elle n'était pas en NB** : jusqu'ici, chaque arrêt d'une réception DATV (zynqrx) relançait le récepteur NB, même quand la carte n'avait jamais été en NB (elle démarre en mode DATV). nbd reprenait alors l'AD9363 et un client qui lit lui-même la radio par IIOD (Zynq interne d'iOS-DATV, SDR Console…) la trouvait occupée. Le retour automatique en NB ne se fait plus que si la réception DATV avait interrompu le NB. Aucune mise à jour des applis n'est nécessaire : elles installent la nouvelle version sur la carte au START suivant.

## Nouveautés de la v1.29

- **Suivi de la balise PSK plus calme et plus sûr** : depuis la v1.23, la boucle de suivi était trop nerveuse. Un seul instant bruité (balise faible, porteuse qui passe) faisait croire à une forte dérive du LNB. La carte continuait sur cette fausse dérive, perdait la balise, puis se recalait parfois ailleurs (vu sur une FishBall : jusqu'à 105 kHz de la balise). Maintenant, un à-coup isolé ne compte plus, seule une erreur qui dure est suivie. Quand la balise est perdue de vue, la dérive estimée revient vers sa moyenne au lieu d'être prolongée. Après une perte, la recherche reprend d'abord là où était la balise.
- **Correction LNB mémorisée seulement après 2 minutes de verrouillage sans coupure**, pour qu'un mauvais verrouillage ne soit plus retenu pour les START suivants. La correction mémorisée par les versions précédentes est oubliée une fois : le premier START prend quelques secondes de plus.
- Aucune mise à jour des applis n'est nécessaire : elles installent la nouvelle version sur la carte au START suivant.

## Nouveautés de la v1.26

- **Le filtre de réception agit enfin sans réducteur de bruit** : jusqu'ici, le son passait toujours dans une bande fixe de 150 à 4150 Hz, quel que soit le filtre choisi (1,8 k, 2,4 k, 2,7 k ou 3,2 k). Le filtre choisi ne s'appliquait qu'avec NR1 ou NR2. Il agit maintenant dans tous les cas : en 2,4 k ou 1,8 k, le souffle aigu au-dessus de la voix disparaît. Aucune mise à jour des applis n'est nécessaire : elles installent la nouvelle version sur la carte au START suivant.

## Nouveautés de la v1.25

- **Synchro de la balise en 1 à 2 secondes au START** : la carte retient la dernière correction du LNB (fichier `lnb_correction`, `lnb_offset` depuis la v1.29, sur la carte SD) et cherche d'abord la balise autour d'elle. Avec la balise PSK, le verrouillage prend environ 2 secondes au lieu de 6. Si le LNB a changé ou trop dérivé, la recherche complète habituelle prend le relais : au pire une seconde de plus qu'avant. Un changement de balise repart aussi de la correction déjà trouvée. Aucune mise à jour des applis n'est nécessaire : elles installent la nouvelle version sur la carte au START suivant.

## Nouveautés de la v1.24

- **Synchro PSK plus rapide** : la balise est cherchée à ±100 kHz (±180 kHz en v1.21 à v1.23). Le premier verrouillage prend environ 5 secondes au lieu d'une dizaine. Un LNB décalé de plus de 100 kHz n'est plus synchronisé.

## Nouveautés de la v1.23

- **Balise PSK moins souvent perdue avec un LNB qui dérive vite** : le suivi suit maintenant la balise 2,5 fois plus vite et tolère un glissement plus brusque (vu chez un utilisateur : balise retrouvée, puis perdue de temps en temps). Le suivi de la balise CW ne change pas.

## Nouveautés de la v1.22

- **Synchro PSK retrouvée avec une balise faible ou un LNB qui dérive** : le filtre anti-SSB de la v1.20 exigeait une raie parfaitement propre et rejetait la vraie balise dès qu'elle était un peu faible, ou qu'elle avait glissé depuis la recherche (vu chez un utilisateur : balise bien visible à −74 kHz, jamais synchronisée). Le candidat est maintenant confirmé par une seconde d'écoute fine autour de lui : une raie nette, et un niveau stable (une voix SSB va et vient, la balise non).

## Nouveautés de la v1.21

- **Balise PSK cherchée jusqu'à ±180 kHz** (±65 kHz avant) : un LNB plus décalé n'était jamais synchronisé. Le premier verrouillage prend maintenant une dizaine de secondes, le temps de balayer toute la plage.

## Nouveautés de la v1.20

- **Plus de faux verrouillage PSK sur une station SSB** : une voix SSB forte, élevée au carré comme la balise, donne des raies qui pouvaient gagner la recherche (vu sur une FishBall, LNB +24,7 kHz : verrouillage 45 kHz à côté, la balise restait à droite). Un verrouillage ne compte maintenant qu'une fois la raie restée stable environ une seconde ; sinon le pic suivant est essayé. La synchro PSK prend 1 à 2 secondes de plus.

## Nouveautés de la v1.19

- **Numéro de version affiché** en haut de l'écran d'accueil, à côté de « QO-100 NB ».

## Nouveautés de la v1.18

> **Utilisateurs Android : installez cette version une fois à la main.**
> Jusqu'à la v1.17, l'appli Android ne vérifie pas les nouvelles versions : elle ne met la carte à jour qu'avec les fichiers qu'elle contient. Si vous avez la v1.15 ou une version plus ancienne, votre carte n'a pas reçu les dernières améliorations :
> - **radio libre au démarrage** pour SDR Console, Webtioune ou Android-DATV, sans passer par STOP ;
> - **radio rendue toute seule** après 2 minutes sans appli ;
> - **synchro PSK corrigée** : plus de faux verrouillage sur une porteuse quand le LNB est très décalé.
>
> Téléchargez l'APK de la [dernière version](https://github.com/F4HSL-Yves/Android-NB/releases/latest), installez-le par-dessus l'ancien (vos réglages sont gardés), puis appuyez sur **START** : la carte est mise à jour en quelques secondes.
> **À partir de cette version, l'appli vérifie à chaque START s'il y a du nouveau sur GitHub et met la carte à jour toute seule, comme l'appli iPhone.**
>
> Attention : n'utilisez pas « Installer / mettre à jour » avec une ancienne appli Android sur une carte déjà mise à jour (par l'iPhone par exemple) : la carte reviendrait à l'ancienne version.

- **Mise à jour automatique de la carte, comme sur iPhone** : à chaque START, l'appli Android regarde sur GitHub s'il existe une version plus récente du programme de la carte, la télécharge et l'installe. Plus besoin d'installer un nouvel APK pour corriger la carte. Il faut installer cette version de l'APK une fois ; ensuite, les mises à jour de la carte se font toutes seules. C'est aussi elle qui apporte à la carte les changements des v1.16 et v1.17 (radio libre au démarrage pour SDR Console, synchro PSK corrigée) si vous veniez d'une version plus ancienne.
- **Nouvelle version de l'appli signalée** : quand une version plus récente de l'APK est publiée, un bandeau en haut de l'écran le dit ; le toucher ouvre la page de téléchargement.

## Nouveautés de la v1.17

- **Plus de faux verrouillage sur une porteuse** : avec un LNB décalé d'environ +25 kHz, la synchro PSK pouvait s'accrocher sur une porteuse fixe 40 kHz à côté de la balise (vu sur une FishBall), et la réception était alors décalée d'autant. La balise PSK n'a pas de porteuse : un signal qui en est une n'est plus pris pour elle, et la recherche essaie les pics suivants de la fenêtre.

## Nouveautés de la v1.16

- **SDR Console utilisable sans l'appli** : la carte démarre maintenant la radio libre, au lieu de lancer la bande étroite. SDR Console, Webtioune ou Android-DATV s'en servent directement ; START dans l'appli reprend la bande étroite.
- **La carte rend la radio toute seule** après 2 minutes sans appli connectée (téléphone éteint sans STOP, par exemple). Réglable par `NB_IDLE_EXIT` dans `/boot/nb/nb.conf` (0 : jamais).

## Nouveautés de la v1.15

- **Synchro PSK aussi sensible qu'avant, et toujours jusqu'à ±60 kHz** : la v1.14 filtrait une bande de ±60 kHz avant d'élever la balise PSK au carré, ce qui mélangeait plus de bruit et la rendait plus difficile à accrocher. La recherche balaie maintenant trois fenêtres étroites (une par seconde) et garde la plus nette. Le verrouillage prend environ 3 secondes.

## Nouveautés de la v1.14

- **Synchro avec un LNB très décalé** : la balise PSK est maintenant cherchée jusqu'à ±60 kHz (±25 kHz avant). Un LNB décalé de +34 kHz n'était pas trouvé, et la carte s'accrochait sur un autre signal au bord de la fenêtre, ce qui décalait toute la réception. Avec un LNB décalé de plus de 25 kHz, choisissez la balise PSK.
- **Plus de faux verrouillage au bord de la fenêtre** : un signal collé au bord de la zone de recherche n'est plus pris pour la balise. La carte continue de chercher (« ? ») au lieu de se caler à côté.

## Nouveautés de la v1.13

- **Synchro sur la balise PSK avec un LNB très précis** (verrouillé GPS, par exemple) : quand le LNB était juste à moins de 150 Hz, la balise PSK tombait dans une zone que la recherche ignorait, et la synchro échouait ou s'accrochait à côté. Cette zone n'est plus ignorée sur la carte. Il faut le nouveau `nbd` sur la carte : START l'installe tout seul.

## Nouveautés de la v1.12

- **Choix de la balise de synchro** : touchez le badge balise en haut de l'accueil pour choisir la balise basse (CW, 10489,500), la balise PSK (10489,750) ou la balise haute (10490,000). Le choix est retenu.
- **Gain du récepteur** dans Réglages réception : Auto (AGC de la carte) ou réglage manuel de 0 à 70 dB. Le choix est retenu.
- **Tampon DMA de réception doublé** (32768 échantillons au lieu de 16384), pour mieux absorber les à-coups de la carte.
- Ces nouveautés demandent le nouveau `nbd` sur la carte : START l'installe tout seul.

## Nouveautés de la v1.11

- **Le curseur suit le doigt** : en glissant sur le spectre vers la droite, le curseur de fréquence part maintenant vers la droite (il partait à l'envers).

## Nouveautés de la v1.10

- **Émission possible sous Android 8 et 9** : ces versions n'ont pas d'encodeur Opus, et le PTT affichait « Micro : Failed to initialize audio/opus ». L'appli embarque maintenant son propre encodeur pour ces téléphones. À partir d'Android 10, rien ne change.

## Nouveautés de la v1.9

- **Installation sur la carte réparée pour Android 8 à 12** : le bouton « Installer / mettre à jour » échouait avec l'erreur « No virtual method toString(Ljava/nio/charset/Charset;) ». L'appli utilisait une fonction qui n'existe que depuis Android 13.

## Nouveautés de la v1.8

- **Émission normale dès le premier START après SDR Console** : SDR Console laisse ses filtres FIR et des horloges calculées pour eux. nbd coupait le filtre d'émission au PTT sans recalculer les horloges, et le signal sortait très faible jusqu'au START suivant. nbd coupe maintenant les filtres avant de régler les horloges, dès son démarrage.

## Nouveautés de la v1.7

- **Le gain TX choisi dans l'appli est retenu** et remis sur la carte à chaque START et à chaque PTT. SDR Console laissait la carte à -40 dB, et il fallait plusieurs START/STOP pour retrouver le niveau.

## Nouveautés de la v1.6

- **L'émission marche après SDR Console** : SDR Console laisse une bande d'émission étroite (1,15 MHz) et un filtre FIR sur la carte, qui atténuaient fortement le signal. nbd remet la bande à 18 MHz et coupe ce filtre à chaque émission. Il n'est plus nécessaire de redémarrer la carte.

## Nouveautés de la v1.5

- **STOP libère toujours la radio**, même pendant « Ça démarre… » ou quand la liaison MQTT se reconnecte. Avant, SDR Console pouvait se retrouver à partager la radio avec la bande étroite (son haché, spectre décalé).
- **La carte se souvient du mode** : après un STOP, elle reste libre pour SDR Console même si elle redémarre. START reprend la bande étroite.

## Nouveautés de la v1.4

- **Sans Arduino par défaut** : le PTT commande directement la sortie RF de la carte. Avec un Arduino de commutation, activer « PTT par l'Arduino » dans **Réglages émission** (à refaire une fois après la mise à jour si on s'en sert).
- **Mode d'emploi** complet de l'appli, ouvert par le bouton **?** à côté du titre de l'accueil.

## Nouveautés de la v1.3

- **PTT et calibration dès la première utilisation** : juste après l'installation, une fois le micro autorisé, le PTT ne réagissait pas et « Calibrer » restait grisé pendant une trentaine de secondes.

## Nouveautés de la v1.2

- **Installation de la carte automatique** : au premier START, l'appli installe QO-100 NB sur la carte toute seule (mot de passe root par défaut de Tezuka), et la met à jour à chaque nouvelle version de l'appli.
- **Démarrage immédiat** : les optimisations FFT sont fournies, nbd ne passe plus plusieurs minutes à les calculer à la première installation.

## Nouveautés de la v1.1

- **Installation de la carte depuis l'appli** : plus rien à copier à la main.
- **START / STOP** en bas de l'accueil, à côté du PTT. STOP rend la radio de la carte : SDR Console (ou un autre logiciel) peut alors s'en servir. START la reprend.
- **Verrouillage balise plus fiable** au démarrage : il ne se cale plus sur le reflet de la balise, et reprend sa recherche après 15 s s'il la perd.

## Ce qu'il faut

- Une carte avec le firmware **Tezuka** (broker MQTT inclus), reliée au LNB et, pour émettre, au PA.
- Un téléphone **Android 8 ou plus récent** sur le même réseau que la carte.
- Facultatif : l'Arduino de commutation PTT (le même qu'avec Android-DATV).

Le firmware de la carte n'est pas modifié. L'application installe elle-même ce qu'il faut sur la carte SD : il n'y a rien à copier depuis un PC.

## Installer

1. Sur le téléphone, ouvrir ce lien, qui donne toujours la dernière version :
   **https://github.com/F4HSL-Yves/Android-NB/releases/latest/download/qo100-nb.apk**
   ou scanner ce QR code :

   ![QR code : télécharger l'APK](https://raw.githubusercontent.com/F4HSL-Yves/Android-NB/main/docs/img/qr-apk.png)

   Si Chrome prévient que le fichier peut être dangereux, choisir « Télécharger quand même ». Ouvrir ensuite le fichier téléchargé. La première fois, Android demande d'autoriser l'installation depuis Chrome : « Paramètres », activer « Autoriser cette source », revenir et toucher « Installer ». Si Play Protect avertit d'une appli inconnue, choisir « Installer quand même ».
2. Dans l'onglet **Réglages réception**, saisir l'adresse de la carte (192.168.1.125 par défaut).
3. Appuyer sur **START** en bas de l'accueil.

Au premier START, l'appli installe QO-100 NB sur la carte toute seule (le bouton affiche « Installation… » quelques secondes) : elle copie le programme et ses scripts dans `/boot/nb` sur la carte SD par ssh, avec le mot de passe root par défaut de Tezuka (`analog`), puis ajoute le lancement au démarrage. Si ce mot de passe a été changé, le saisir dans **Réglages réception**, « Installer sur la carte », et appuyer une fois sur **Installer / mettre à jour**.

La bande étroite démarre aussitôt, puis à chaque mise sous tension (sauf après un STOP, voir plus bas). Un démarrage DATV (Webtioune, Android-DATV) reprend la radio automatiquement, puis la rend à la bande étroite quand il s'arrête. Pour SDR Console, qui ne prévient pas la carte, appuyer d'abord sur **STOP**.

4. Pour émettre, dans **Réglages émission** :
   - activer « PTT par l'Arduino » seulement si un Arduino commande le PA (désactivé par défaut) ;
   - lancer **Calibrer** une fois pour régler la correction TX (émet une porteuse quelques secondes).
   Le gain TX se règle sur l'accueil.

Les réglages de la carte sont dans `/boot/nb/nb.conf`, que les mises à jour ne remplacent pas :
- retirer `--tx` pour une carte en réception seule ;
- retirer `--beacon 10489750000` pour se caler sur la balise CW à 10489,500 au lieu de la balise PSK centrale (celle qu'utilise SDR Console).

Sans l'appli, le zip `qo100-nb-carte-….zip` contient les mêmes fichiers : copier son dossier `nb` dans la partition `boot` de la carte SD, puis lancer une fois `sh /boot/nb/install.sh` par ssh.

## Mettre à jour

Installer le nouvel APK par-dessus l'ancien (même lien), puis appuyer sur **START** : l'appli met la carte à jour toute seule, et ses réglages sont conservés.
