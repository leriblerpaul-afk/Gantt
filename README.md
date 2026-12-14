<p align="center">
  <img src="docs/logo.png" width="112" alt="Logo Gantt">
</p>

<h1 align="center">Gantt</h1>

<p align="center">Application Android personnelle de planning et de suivi de projets : diagramme de Gantt interactif, points d'avancement datés, historique, fonctionnement 100 % hors connexion.</p>

---

## Sommaire

- [Fonctionnalités](#fonctionnalités)
- [Installer l'application sur le téléphone](#installer-lapplication-sur-le-téléphone)
- [Signature pérenne (à faire une seule fois)](#signature-pérenne-à-faire-une-seule-fois)
- [Publier une nouvelle version](#publier-une-nouvelle-version)
- [Importer le fichier Excel existant](#importer-le-fichier-excel-existant)
- [Sauvegarde, restauration, changement de téléphone](#sauvegarde-restauration-changement-de-téléphone)
- [Architecture technique](#architecture-technique)
- [Compiler localement](#compiler-localement)
- [Tests](#tests)
- [Confidentialité](#confidentialité)

## Fonctionnalités

| Domaine | Contenu |
|---|---|
| **Diagramme de Gantt** (écran d'accueil) | Rendu natif sur Canvas (pas de WebView), colonne des intitulés fixe et en-têtes temporels fixes, lignes parfaitement synchronisées (un seul moteur de rendu), virtualisation (seules les lignes visibles sont dessinées), défilement horizontal et vertical avec inertie et verrouillage d'axe, zoom à deux doigts centré sur les doigts, échelles Jours / Semaines / Mois / Trimestres / Années, week-ends discrets, ligne « Aujourd'hui », bouton « Aujourd'hui », aller à une date, afficher tout le planning, mode paysage optimisé, plein écran. |
| **Barres** | Fond désaturé + partie remplie = avancement réel, pourcentage affiché si la place le permet, coche discrète si terminée, retard signalé par un contour et un trait pointillé jusqu'à aujourd'hui (sans rougir l'interface), attente/blocage en pointillé ambre, jalons en losange. |
| **Modification depuis le diagramme** | Appui : fiche de la tâche. Appui long : menu (modifier, ajouter un point d'avancement, dupliquer, déplacer, supprimer). Mode édition protégé (à activer explicitement) pour déplacer une barre ou étirer ses extrémités. La position du diagramme n'est jamais réinitialisée. |
| **Groupes** | Création, renommage, couleur (palette ou nuance personnalisée), réorganisation, repli/déploiement animé (un ou tous), synthèse du groupe replié (x/y terminées, avancement moyen, barre temporelle), archivage, suppression avec choix « supprimer les tâches » ou « les déplacer ». |
| **Tâches** | Intitulé, groupe, dates (calendrier), avancement (curseur, saisie précise, raccourcis 0/25/50/75/100 %, « Terminer » en un appui), notes, priorité, couleur, attente/blocage + motif, rappel. Durée calculée. Statut automatique (À venir, En cours, Non démarrée, Terminée, En retard) conservé en parallèle du blocage. Date réelle d'achèvement enregistrée sans toucher la date de fin prévue. |
| **Points d'avancement** | Date (aujourd'hui par défaut), titre, commentaire, type facultatif avec icône (rencontre, réunion, appel, courriel, visite de terrain, document, décision, point de vigilance, autre), nouvel avancement facultatif. Marqueurs sur la barre, regroupés en marqueur numéroté quand ils sont trop proches, accessibles individuellement en zoomant, y compris hors période prévue. |
| **Historique** | Timeline verticale dans la fiche : annotations, changements d'avancement (25 % → 40 %) et de dates prévues. Vue « Activité récente » tous projets depuis l'onglet Tâches. |
| **Liste** | Tâches groupées par projet, dates, avancement, statut, nombre d'annotations ; recherche (tâches, groupes, annotations) ; filtres Toutes / En cours / À venir / Terminées / En retard / En attente / Par groupe ; masquer les terminées (liste et diagramme). Filtres mémorisés. |
| **Données** | Base locale Room (SQLite, journal WAL), enregistrement automatique, migrations versionnées, sauvegarde de sécurité quotidienne et avant chaque opération importante, annulation rapide (Snackbar) après suppression. |
| **Import / export** | Import XLSX avec prévisualisation, correction obligatoire des dates invalides, sans doublons ; export JSON complet (vérifié après écriture), restauration, partage ; export Excel structuré (Tâches, Groupes, Annotations, Historique), réimportable ; export PDF du diagramme (période et groupes au choix). |
| **Rappels** (facultatifs, désactivés par défaut) | Une notification de synthèse le matin s'il y a des échéances proches / du jour / un rappel personnalisé ; rappel hebdomadaire de mise à jour. |
| **Apparence** | Identité visuelle propre (indigo, bleu profond, turquoise), police Inter, thème clair / sombre / automatique, icône adaptative (et monochrome Android 13+), écran de lancement, animations courtes qui respectent le réglage système « Supprimer les animations ». |

Volontairement exclus : comptes, serveur, collaboration, budgets, dépendances entre tâches, chemin critique, publicité, abonnement.

## Installer l'application sur le téléphone

1. Ouvrir l'onglet **Actions** du dépôt GitHub, puis la dernière exécution réussie du workflow **Android** (coche verte).
2. En bas de la page, section **Artifacts**, télécharger **Gantt-x.y.z-apk** (fichier ZIP contenant l'APK).
3. Sur le téléphone, ouvrir l'APK et autoriser l'installation depuis cette source si Android le demande.

Pour une version publiée (tag `v…`), l'APK est aussi disponible dans **Releases**, téléchargeable directement depuis le téléphone.

> ⚠️ N'installez que des APK **signés avec la clé définitive** (fichier nommé `Gantt-x.y.z.apk`, sans la mention `NON-SIGNE`). Ainsi chaque nouvelle version s'installe **par-dessus** la précédente, sans désinstallation et **sans perte de données**.

## Signature pérenne (à faire une seule fois)

Android n'accepte une mise à jour que si elle est signée avec la **même clé** que la version installée. La clé privée n'est **jamais** stockée dans le dépôt : elle est fournie à GitHub Actions sous forme de *secrets* chiffrés.

1. Dans le dépôt GitHub : **Settings → Secrets and variables → Actions → New repository secret**.
2. Créer ces quatre secrets :

| Nom du secret | Valeur |
|---|---|
| `GANTT_KEYSTORE_BASE64` | le contenu du fichier `gantt-release.jks` encodé en Base64 (une seule ligne) |
| `GANTT_KEYSTORE_PASSWORD` | mot de passe du keystore |
| `GANTT_KEY_ALIAS` | `gantt` |
| `GANTT_KEY_PASSWORD` | mot de passe de la clé |

3. Relancer le workflow (**Actions → Android → Run workflow**). L'APK produit s'appelle alors `Gantt-x.y.z.apk` et le journal affiche l'empreinte SHA-256 du certificat.

**Conservez précieusement** le fichier `gantt-release.jks` et ses mots de passe (gestionnaire de mots de passe + copie hors ligne). Sans eux, aucune mise à jour ne pourra être installée par-dessus l'application : il faudrait la désinstaller (après avoir exporté une sauvegarde).

Pour créer une nouvelle clé (uniquement si vous n'en avez pas encore) :

```bash
keytool -genkeypair -v -keystore gantt-release.jks -alias gantt -keyalg RSA -keysize 4096 -validity 18250
base64 -w0 gantt-release.jks > gantt-release.jks.base64.txt   # macOS : base64 -i gantt-release.jks
```

Tant que les secrets ne sont pas configurés, le workflow produit un APK `…-NON-SIGNE.apk` qui ne peut pas être installé tel quel.

## Publier une nouvelle version

1. Modifier `GANTT_VERSION_NAME` dans `gradle.properties` (ex. `1.0.0` → `1.1.0`). Le `versionCode` Android est calculé automatiquement (`MAJEUR×10000 + MINEUR×100 + CORRECTIF`), il augmente donc toujours.
2. Pousser sur `main` : le workflow compile, teste et publie l'APK en artefact.
3. Facultatif : créer un tag `v1.1.0` pour obtenir une **Release** GitHub avec l'APK attaché.
4. Installer l'APK par-dessus l'ancienne version : les données sont conservées (la base est migrée, jamais effacée).

Règle de développement : toute évolution du schéma de base incrémente `GanttDatabase.VERSION` et ajoute une migration explicite ; `fallbackToDestructiveMigration` est interdit.

## Importer le fichier Excel existant

**Paramètres → Importer un fichier Excel (.xlsx)**, puis choisir le fichier sur le téléphone.

- Feuille lue : `PlanningProjet` (à défaut, la première feuille).
- Colonne **B** : intitulé (une ligne de texte sans dates = un **groupe**), **C** : avancement (décimal Excel : `0,4` = 40 %), **D** : début, **E** : fin. La durée (G) est recalculée ; la grille temporelle, les cellules d'instructions, les lignes vides et techniques sont ignorées.
- Une **prévisualisation** liste groupes, tâches, lignes ignorées et avertissements.
- Les **dates invalides** (ex. `31/9/27`, septembre n'ayant que 30 jours) sont signalées et **doivent être corrigées** dans la prévisualisation : l'application ne choisit jamais une date à votre place.
- Les importations répétées **ne créent pas de doublons** : groupes et tâches sont reconnus par leur intitulé (casse, accents et espaces ignorés) ; les tâches existantes peuvent être mises à jour (dates, avancement) en conservant leurs annotations.
- Une sauvegarde de sécurité est créée automatiquement avant l'import.
- Un export Excel de Gantt (feuille « Tâches ») est également réimportable.

## Sauvegarde, restauration, changement de téléphone

- **Automatique** : chaque modification est enregistrée immédiatement dans la base locale. Une sauvegarde de sécurité est faite chaque jour et avant chaque import, restauration ou suppression de groupe (20 dernières conservées, restaurables dans **Paramètres → Sauvegardes de sécurité**).
- **Export complet (JSON)** : groupes, tâches, annotations, historique. Le fichier est relu et vérifié après écriture.
- **Partager une sauvegarde** : envoi par courriel, Drive, etc.
- **Nouveau téléphone** : installer Gantt, puis **Paramètres → Restaurer une sauvegarde (JSON)**.
- **Export Excel** : feuilles Tâches, Groupes, Annotations, Historique.
- **Export PDF** : diagramme sur la période et les groupes choisis (A4 paysage).

## Architecture technique

Kotlin · Jetpack Compose · Material 3 fortement personnalisé · Room/SQLite · DataStore · Coroutines/Flow · WorkManager · Gradle (catalogue de versions) · GitHub Actions.

```
app/src/main/java/com/gantt/personal/
├── data/        base Room (entités, DAO, migrations), dépôt, préférences DataStore
├── domain/      règles métier pures : statuts, durées, dates, palette, types d'annotation
├── gantt/       moteur du diagramme : échelles et graduations, mise en page des lignes,
│                regroupement des marqueurs, état de vue (zoom/défilement), rendu Canvas + gestes
├── io/          lecteur/écrivain XLSX autonomes, import Excel, sauvegarde JSON, export PDF
├── notifications/ rappels locaux (WorkManager)
└── ui/          écrans Compose (Planning, Tâches, Paramètres), fiches, thème
```

Choix notables :
- **Dates calendaires locales** stockées en « epoch day » : aucun décalage de jour lié aux fuseaux horaires.
- **Diagramme dessiné dans un seul Canvas** (intitulés + frise) à partir de la même liste de lignes : la synchronisation est structurelle, pas « recollée » entre deux listes.
- **Pas d'Apache POI** : un lecteur/écrivain XLSX minimal (ZIP + XML) garde l'APK léger et rapide.
- **État de vue dans le ViewModel** et `configChanges` gérés par Compose : rotation et ouverture des fiches sans perte de position ni de zoom.

## Compiler localement

Prérequis : JDK 17 et le SDK Android (Android Studio suffit).

```bash
./gradlew testDebugUnitTest          # tests unitaires
./gradlew assembleDebug              # APK de développement (s'installe à côté de la version normale)
./gradlew assembleRelease            # APK release (signé si keystore.properties ou variables GANTT_* présentes)
```

Signature locale facultative : créer `keystore.properties` (ignoré par git) :

```properties
storeFile=/chemin/vers/gantt-release.jks
storePassword=...
keyAlias=gantt
keyPassword=...
```

## Tests

| Type | Où | Contenu |
|---|---|---|
| Unitaires (JVM) | `app/src/test` | statuts et durées, import Excel (structure PlanningProjet fictive : groupes, pourcentages décimaux, date « 31/9/27 », instructions ignorées), export JSON et XLSX réimportables, graduations temporelles, mise en page et recherche de lignes sur 600 tâches, regroupement des marqueurs |
| Instrumentés (émulateur, CI) | `app/src/androidTest` | scénarios base de données (création, modification, déplacement, réorganisation, repli, annotations, suppression + annulation, sauvegarde/restauration, import sans doublon, 500 tâches + 1000 annotations), persistance après réouverture, validation du schéma, parcours utilisateur complet au doigt (création, glisser, pincer, fiche, point d'avancement, recherche, thème sombre, rotation, plein écran) avec captures d'écran |
| Mise à jour (émulateur, CI) | `scripts/emulator-tests.sh` | installation de la version N, données créées, installation de N+1 par-dessus, vérification des données |
| Démarrage release (émulateur, CI) | `scripts/emulator-tests.sh` | lancement de l'APK minifié, vérification de l'absence de plantage |

Les captures d'écran de l'émulateur sont disponibles dans l'artefact **rapport-emulateur** de chaque exécution.

## Confidentialité

Aucune donnée professionnelle réelle n'est présente dans ce dépôt : les tests et captures utilisent exclusivement des données fictives. Le fichier Excel réel s'importe uniquement dans l'application, sur le téléphone. L'application ne demande aucun accès réseau.

Police Inter : © The Inter Project Authors, licence SIL Open Font License 1.1 (`licenses/Inter-OFL.txt`).
