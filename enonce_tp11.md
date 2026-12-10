# TP 11 — Release automatisée

> Module CI/CD — Git, GitHub Actions & Docker · Durée estimée : 1h · Niveau : avancé

## Objectifs d'apprentissage

À l'issue de ce TP, vous êtes capable de :

- brancher release-please sur un projet Maven et lire la Release PR qu'il maintient ;
- faire la chaîne complète : Conventional Commits → version calculée → tag → GitHub Release →
  CHANGELOG ;
- taguer l'image Docker avec la version publiée, et non avec un SHA de plus ;
- expliquer pourquoi un tag créé par un workflow ne déclenche pas un autre workflow, et contourner
  cette limite ;
- produire une release à la main quand l'automatisation est en panne.

## Contexte

Jusqu'ici vos images portent des empreintes de commit. Personne ne sait dire ce que contient
`ghcr.io/…:sha-9f3c2a1` ni si elle est plus récente que celle d'hier. La version est le nom que
prend un état du code quand on décide qu'il sort.

## Prérequis

- La CLI `gh` installée et connectée (`gh auth status`) : l'étape 13 publie depuis votre poste.
- TP 10 terminé : `image.yml` construit, scanne et publie l'image ; le SBOM `target/bom.json` est
  produit à la phase `package`.
- Le ruleset de `main` est en place depuis le TP 08 : PR obligatoire, checks `build (21)` et
  `build (25)` exigés. Vous ne poussez donc plus rien directement sur `main` : chaque commit des
  étapes ci-dessous arrive par une PR fusionnée en squash.
- Dans Settings → General → Pull Requests : **« Allow squash merging » activé**, les deux autres
  modes désactivés, et son **« Default commit message » réglé sur « Pull request title »**. Sans ce
  second réglage, une PR d'un seul commit arrive sur `main` sous le titre de ce commit, pas sous
  celui de la PR.
- Dans Settings → Actions → General : « Allow GitHub Actions to create and approve pull
  requests » coché. Sans lui, release-please ne peut pas ouvrir sa PR.

## Instructions

Ce TP demande quatre notes dans `journal.md`. Dans chacune, vous écrivez trois lignes au plus : la
prédiction, ce que la consigne demande de noter, et l'écart en une phrase si la prédiction était
fausse ; ce que vous collez ne compte pas. Un tableau compte pour une note. Des puces suffisent : la
rédaction n'est pas jugée.

### 1 — Pourquoi le squash, d'abord (10 min)

1. Regardez `git log --oneline main` : les messages qui s'y trouvent sont ceux que l'outil va lire.
2. Repérez ceux qui ne commencent pas par un type (`feat:`, `fix:`, `ci:`…), et les « Merge pull
   request #… » s'il y en a. La diapo « Toute la chaîne repose sur le squash » dit ce que l'outil
   tirerait de tels messages. C'est pour eux que l'étape 3 pose `bootstrap-sha` : l'outil ne lira
   que ce qui vient après.

### 2 — La Release PR (15 min)

3. Créez trois fichiers dans une même PR, intitulée `ci: …` (un type que release-please ignore).

   `release-please-config.json`, à la racine :

   ```json
   {
     "packages": { ".": { "release-type": "maven", "skip-snapshot": true } },
     "bootstrap-sha": "<SHA de main au moment où vous ouvrez cette PR>"
   }
   ```

   `.release-please-manifest.json`, à la racine : `{ ".": "0.1.0" }`.

   Sans ces deux fichiers, release-please ne connaît aucune release précédente : il lit tout
   l'historique depuis le premier commit et propose `1.0.0` d'emblée. Le manifeste lui donne le
   point de départ (`0.1.0`) et `bootstrap-sha` la borne de l'historique à lire.
   `skip-snapshot` évite une seconde PR « SNAPSHOT » après chaque release, propre aux projets Maven.

   Puis `.github/workflows/release.yml`, déclenché sur `push` vers `main` :

   ```yaml
   permissions:
     contents: read                # par défaut, rien en écriture

   jobs:
     release:
       runs-on: ubuntu-latest
       permissions:
         contents: write           # créer le tag et la Release
         pull-requests: write      # tenir la Release PR à jour
       outputs:
         release_created: ${{ steps.release.outputs.release_created }}
         tag_name: ${{ steps.release.outputs.tag_name }}
       steps:
         - id: release
           # action tierce : épinglée par SHA, comme au TP 10 ; elle lit les deux fichiers JSON
           uses: googleapis/release-please-action@45996ed1f6d02564a971a2fa1b5860e934307cf7  # v5.0.0
   ```

   Les deux `outputs` serviront à l'étape 10 : un autre job y lira si une version vient de sortir,
   et laquelle.
4. Copiez ce tableau dans `journal.md`. Il sert aux étapes 4 à 6 : avant chaque fusion, écrivez
   la version que vous attendez, avec l'heure ; après, la version que la Release PR propose.

   ```markdown
   | PR fusionnée | Version attendue (heure) | Version proposée |
   | ------------ | ------------------------ | ---------------- |
   | `fix: …`     |                          |                  |
   | `feat: …`    |                          |                  |
   | `feat!: …`   |                          |                  |
   ```

   Fusionnez une PR intitulée `fix: …`, puis ouvrez la Release PR créée et regardez ce qu'elle
   modifie. Si `git-cliff` est installé sur votre poste, `git cliff --bumped-version` donne un
   second avis.
5. Fusionnez une PR `feat: …` ; la Release PR se met à jour. Remplissez la deuxième ligne.
6. Fusionnez une PR dont le corps du commit contient `BREAKING CHANGE:` (ou dont le titre porte
   `feat!:`). Remplissez la troisième ligne.
7. Regardez maintenant les checks de la Release PR, **sans rien toucher** et sans lire la partie
   suivante. Notez dans `journal.md`, avec l'heure, combien de checks vous y voyez, et combien vous
   en attendez si vous la fermez puis la rouvrez vous-même.

### 3 — Publier, et le mur du `GITHUB_TOKEN` (25 min)

Une règle de la plateforme commande la suite : **ce qu'un workflow crée avec le
`GITHUB_TOKEN` ne déclenche aucun autre workflow.** GitHub l'impose pour qu'un workflow ne puisse
pas en lancer un autre, qui en relancerait un troisième, sans fin. Deux conséquences ici :

```text
push sur main ──► release.yml
                   │
                   ├─ job release (release-please, avec le GITHUB_TOKEN)
                   │     ├─ ouvre ou met à jour la Release PR ...... aucun check ne s'y lance
                   │     └─ Release PR fusionnée : tag vX.Y.Z ..... image.yml ne se réveille pas
                   │
                   └─ job image (needs: release, si une version est sortie)
                         build → smoke test → push ghcr.io/…:X.Y.Z → SBOM attaché
```

8. Fermez la Release PR, puis rouvrez-la (bouton « Close pull request » puis « Reopen ») : votre
   geste est un événement humain, il déclenche la CI. Notez le nombre de checks réel à côté de
   votre prédiction de l'étape 7 : c'est la même note. Fusionnez ensuite en squash.

   > Faites cette réouverture juste avant de fusionner : chaque PR fusionnée sur `main` fait
   > réécrire la Release PR par release-please, avec le `GITHUB_TOKEN`, et ses checks redeviennent
   > absents.

9. Vérifiez ce qui est apparu : un tag, une GitHub Release, un `CHANGELOG.md`, et la version du
   `pom.xml`. Collez dans `journal.md` le nom du tag et les trois premières lignes du CHANGELOG.
   Allez voir l'onglet Actions : `image.yml` s'est-il lancé sur ce tag ? Notez-le, et le jeton
   qui a poussé ce tag d'après le schéma ci-dessus.
10. Ajoutez à `release.yml` un second job `image`, qui ne tourne que si une version vient de
    sortir :

    ```yaml
      image:
        needs: release
        if: needs.release.outputs.release_created == 'true'
        runs-on: ubuntu-latest
        permissions:
          contents: write           # gh release upload
          packages: write           # push sur GHCR
    ```

    Ses étapes sont celles de votre `image.yml` (calcul de `IMAGE` en minuscules, build, smoke
    test, login, push), avec deux différences : le checkout porte sur
    `ref: ${{ needs.release.outputs.tag_name }}`, et `docker/metadata-action` produit un tag
    **sémantique** : `type=semver,pattern={{version}},value=${{ needs.release.outputs.tag_name }}`.
    Cette copie des étapes de `image.yml` est volontaire : le TP 13, si votre parcours le
    comporte, la fera disparaître.
11. Attachez à la Release le SBOM du TP 10, dans le même job : `actions/setup-java@v6` (Temurin
    25), `mvn -B package -DskipTests`, puis `gh release upload <tag> target/bom.json` avec
    `GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}`.
12. Publiez une **seconde** version : fusionnez une nouvelle PR `fix: …`, rouvrez la Release PR,
    fusionnez-la. Vérifiez dans Packages que deux images portent chacune sa version, et que le SBOM
    se télécharge depuis la page de la dernière Release. Le TP 12 a besoin de ces deux images pour
    faire un retour en arrière.

<details>
<summary>Indice — la Release PR n'apparaît jamais</summary>

Quatre causes, dans cet ordre : le job n'a pas `contents: write` et `pull-requests: write` ; les
Actions n'ont pas le droit de créer des PR (Settings → Actions → General) ; les deux fichiers JSON
manquent ou sont mal nommés (le log du job le dit) ; ou aucun commit postérieur à `bootstrap-sha`
ne porte un type que release-please prend en compte (`chore:` ou `ci:` seuls ne déclenchent rien).
</details>

<details>
<summary>Indice — le job <code>image</code> est toujours « skipped »</summary>

Les sorties d'une action sont des chaînes de caractères. `if: needs.release.outputs.release_created`
seul fonctionne, mais une comparaison doit se faire avec `'true'`, entre guillemets simples. Et
vérifiez que le job `release` déclare bien ses `outputs` : sans eux, `needs.release.outputs` est
vide.
</details>

### 4 — Sans l'outil (10 min)

13. L'automatisation tombe en panne un vendredi. Produisez une release **à la main** sur une
    branche d'essai :

    ```bash
    gh release create v0.0.1-test --generate-notes --target <branche>
    ```

    Allez voir l'onglet Actions : cette fois, `image.yml` se lance sur le tag, et publie une image
    `0.0.1-test`. Le tag a été créé avec **votre** jeton d'utilisateur, pas avec le `GITHUB_TOKEN` :
    c'est le contre-exemple de l'étape 9. Supprimez cette image de Packages après l'étape 14.

14. Collez dans `journal.md` la première section des notes générées, et notez ce que la section la
    plus récente de votre `CHANGELOG.md`, en tête, porte qu'elles n'ont pas. Supprimez ensuite la
    release d'essai et son tag (`gh release delete v0.0.1-test --cleanup-tag`).

## Livrables

- Le dépôt : `release.yml` à deux jobs, **deux** Releases publiées avec leurs tags et leur
  CHANGELOG, deux images GHCR portant chacune sa version, un SBOM attaché à la dernière Release.
- `journal.md`, à la racine du dépôt, quatre notes : le tableau des versions (étapes 4 à 6) ; vos
  deux prédictions de checks (étape 7) et le nombre constaté (étape 8) ; le tag, l'extrait de
  CHANGELOG, et ce que vous avez noté sur `image.yml` (étape 9) ; les notes générées et l'écart
  avec le CHANGELOG (étape 14).

**Terminé quand** : une PR `fix:` fusionnée sur `main` fait apparaître une Release PR dont la
fusion publie une version et une image portant ce numéro, sans qu'aucune version ne soit écrite à
la main nulle part.

## Pour aller plus loin (optionnel)

- Remplacez release-please par `git-cliff` pour générer le CHANGELOG et comparez les deux sorties
  sur le même historique.
- Regardez ce que release-please fait d'un commit `chore(deps):` créé par Dependabot. Est-ce le
  comportement que vous voulez ?
