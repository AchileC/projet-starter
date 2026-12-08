# TP 07 — Premier workflow CI

> Module CI/CD — Git, GitHub Actions & Docker · Durée estimée : 1h · Niveau : intermédiaire

Les TP sont numérotés sur l'ensemble du module. Si votre parcours commence ici, les TP 01 à 06
sont ceux du module de versioning, suivi l'an dernier : le rappel Git du cours en reprend
l'essentiel.

## Objectifs d'apprentissage

À l'issue de ce TP, vous êtes capable de :

- écrire un workflow GitHub Actions qui compile et teste un projet Maven à chaque push et à chaque
  Pull Request ;
- exécuter ce workflow sur plusieurs versions de JDK grâce à une matrice, et mettre les dépendances
  en cache ;
- publier le `.jar` produit en artifact, et le retrouver depuis l'interface GitHub.

## Contexte

Le projet `demo-cicd` compile sur votre poste. Cela ne prouve rien : il doit compiler sur une
machine qui ne connaît ni votre `~/.m2`, ni votre JDK, ni vos réglages d'IDE. Une intégration
continue fait exactement cela, à chaque push et sur chaque Pull Request.

## Prérequis

- TP 06 terminé, ou le module de versioning suivi l'an dernier : vous savez ouvrir une PR sur un
  dépôt protégé.
- Le dossier `projet-starter/`, fourni dans l'archive de ce TP, copié à la racine d'un dépôt
  GitHub **public** à vous (`demo-cicd-<votre-nom>`). Les règles de protection, les environnements
  et l'analyse de code ne sont gratuits que sur un dépôt public.
- JDK 25 et Maven 3.9+ en local.

## Instructions

Ce TP demande trois notes dans `journal.md`, que vous créez à l'étape 2. Dans chacune, vous écrivez
trois lignes au plus : la prédiction, ce que la consigne demande de noter, et l'écart en une phrase
si la prédiction était fausse ; ce que vous collez ne compte pas. Un tableau compte pour une note.
Des puces suffisent : la rédaction n'est pas jugée.

### 1 — Le projet sur GitHub (10 min)

1. Copiez `projet-starter/` à la racine d'un dépôt neuf et lancez `mvn -B verify` en local. Il doit
   passer avant tout push : ce que la CI refuserait, autant le voir d'abord chez vous.
2. Créez `journal.md` à la racine du dépôt, avec un titre `## TP 07`. Commitez, poussez sur `main`.

### 2 — Le workflow minimal (15 min)

3. Créez `.github/workflows/ci.yml`. Il se déclenche sur `push` vers `main` **et** sur
   `pull_request`. Un seul job, `build`, sur `ubuntu-latest`, avec trois étapes : `checkout`,
   `setup-java` (distribution `temurin`, version `25`, cache `maven`), puis `mvn -B verify`.
   Posez en tête du fichier :

   ```yaml
   permissions:
     contents: read
   ```

   Le jeton que GitHub prête au workflow (`GITHUB_TOKEN`) n'a alors que le droit de lire le code.
   Une action qui en demande plus échouera de façon visible ; les TP suivants élargissent ce droit
   job par job, seulement là où une action l'exige.
4. Copiez ce tableau dans `journal.md`. **Avant de pousser**, remplissez la ligne « prévu » :
   l'heure, et combien de temps vous pensez que le job prendra. Poussez, ouvrez l'onglet Actions,
   puis remplissez la ligne du premier run :

   ```markdown
   | Run     | Heure | Durée | Lien du run |
   | ------- | ----- | ----- | ----------- |
   | prévu   |       |       | —           |
   | 1er run |       |       |             |
   | 2e run  |       |       |             |
   ```

5. Relancez le même workflow (« Re-run all jobs ») et complétez la ligne du second run. Dans le
   log de l'étape `setup-java` des deux runs, collez pour chacun la ligne qui dit
   si le cache Maven a été trouvé (`Cache restored from key` ou `cache is not found`).

### 3 — La matrice (15 min)

6. Faites tourner le job sur **deux** JDK, 21 et 25, avec `strategy.matrix`. Le nom du job doit
   faire apparaître la version (`build (21)`, `build (25)`). Ajoutez `fail-fast: false` dans
   `strategy` : par défaut, l'échec d'une branche annule l'autre, et vous ne sauriez plus si le
   problème touche les deux JDK ou un seul.

   ```text
   ci.yml (workflow)
   └── job build ── strategy.matrix.java: [21, 25]
         ├── build (21)   une machine neuve, JDK 21 : checkout → setup-java → mvn verify
         └── build (25)   une autre machine neuve, JDK 25 : les mêmes étapes, en parallèle
   ```

   Chaque branche de la matrice est un job à part, sur sa propre machine : c'est ce nom,
   `build (21)`, qui apparaîtra comme check sur vos PR.
7. Provoquez un échec instructif : dans `pom.xml`, passez `maven.compiler.release` à `25`, poussez.
   Copiez dans `journal.md` le message d'erreur **exact** de la branche 21, puis remettez `21`.
   Notez quelle branche de la matrice compile encore quand le réglage vaut 25.

### 4 — L'artifact (15 min)

8. Ajoutez une étape qui publie le jar construit par la branche 25 :

   ```yaml
   - if: matrix.java == '25'
     uses: actions/upload-artifact@v7
     with:
       name: demo-cicd-jar
       path: target/demo-cicd-*.jar
       if-no-files-found: error
   ```

   Le `if` n'est pas décoratif : dans un même run, deux artifacts ne peuvent pas porter le même
   nom. Sans lui, les deux branches publient `demo-cicd-jar` et la seconde échoue.

9. Téléchargez l'artifact depuis l'interface, décompressez, lancez `java -jar` dessus et appelez
   `/version`. Collez la réponse dans `journal.md`.
10. `if-no-files-found: error` : retirez-le, changez le chemin pour un dossier qui n'existe pas et
    poussez. Dans la même note que l'étape 9, collez la ligne que l'étape d'upload affiche, et
    notez la couleur du job et ce que contient le run en artifacts. Remettez ensuite le chemin et
    `if-no-files-found: error`.

### 5 — Le badge (5 min)

11. Ajoutez le badge du workflow en tête du `README.md` du dépôt, et vérifiez qu'il passe au vert.

<details>
<summary>Indice — le job échoue sur « no pom.xml found »</summary>

Le `projet-starter/` doit être **à la racine** du dépôt, pas dans un sous-dossier. Sinon, indiquez
le répertoire de travail : `working-directory: projet-starter` sur l'étape `run`, ou déplacez les
fichiers.
</details>

## Livrables

- Le dépôt public, avec `.github/workflows/ci.yml`, un run vert sur `main` et un badge dans le
  `README.md`.
- `journal.md`, à la racine du dépôt : le tableau des durées avec votre prédiction datée et les
  liens des deux runs, les deux lignes de cache (étapes 4 et 5) ; le message d'erreur verbatim et la
  branche qui compile encore (étape 7) ; la réponse de `/version` de l'artifact téléchargé, la ligne
  de l'upload sans fichier, la couleur du job et ce que le run contient (étapes 9 et 10).

**Terminé quand** : une PR ouverte sur ce dépôt affiche deux checks verts (`build (21)` et
`build (25)`) et que l'artifact est téléchargeable depuis le run.

## Pour aller plus loin (optionnel)

- Ajoutez `concurrency` pour annuler le run précédent quand vous poussez deux fois de suite.
- Remplacez `runs-on: ubuntu-latest` par une matrice à deux systèmes (`ubuntu-latest`,
  `windows-latest`). Qu'est-ce qui casse en premier ?
