# Notes — GitHub Actions vs GitLab CI (TP 07)

Ce fichier est mis à jour au fil du TP 07 pour faire le pont entre **GitLab CI** (`.gitlab-ci.yml`) et **GitHub Actions** (`.github/workflows/*.yml`).

---

## 1. Vue d'ensemble et organisation des fichiers

| Concept | GitLab CI | GitHub Actions |
| --- | --- | --- |
| Emplacement du pipeline | Un fichier unique `.gitlab-ci.yml` à la racine (découpable via `include:`) | Un ou plusieurs fichiers YAML dans `.github/workflows/` (ex. `.github/workflows/ci.yml`) |
| Hiérarchie | `pipeline` → `stages` → `jobs` → `script` | `workflow` → `jobs` → `steps` (`uses` ou `run`) |
| Exécution des jobs par défaut | Séquentielle par `stage`, parallèle dans un même `stage` | **Parallèle par défaut** entre tous les jobs (dépendances via `needs:`) |
| Clonage du dépôt | **Automatique** au début de chaque job | **Explicite** : il faut ajouter `uses: actions/checkout@v4` |
| Environnement d'exécution | Conteneur Docker via `image:` (+ choix du runner via `tags:`) | VM complète via `runs-on: ubuntu-latest` (ou `container:` pour du Docker) |

---

## 2. Déclencheurs, permissions, étapes et cache (Étapes 3 à 5)

### Déclencheurs (`on:` vs `workflow:rules` / `rules:`)

En **GitLab CI**, on filtre généralement avec `rules:` (ou `workflow:rules:` au niveau pipeline) sur `$CI_PIPELINE_SOURCE` et `$CI_COMMIT_BRANCH` :

```yaml
# GitLab CI
workflow:
  rules:
    - if: '$CI_PIPELINE_SOURCE == "merge_request_event"'
    - if: '$CI_COMMIT_BRANCH == "main"'
```

En **GitHub Actions**, on déclare des événements dans `on:` :

```yaml
# GitHub Actions
on:
  push:
    branches: [main]
  pull_request:
```

> **Point d'attention** : `pull_request:` sans filtre de branche se déclenche sur toute PR ouverte/mise à jour (équivalent de `$CI_PIPELINE_SOURCE == "merge_request_event"`).

### Permissions du jeton (`permissions:` vs `CI_JOB_TOKEN`)

- **GitLab CI** : `CI_JOB_TOKEN` hérite par défaut des droits de l'utilisateur qui lance le pipeline (avec des restrictions d'accès configurables dans *Settings > CI/CD > Job token permissions*).
- **GitHub Actions** : `GITHUB_TOKEN` a ses droits déclarés **directement dans le YAML** via `permissions:`. Poser `permissions: contents: read` en tête du fichier applique le principe du moindre privilège à tout le workflow (lecture seule du code).

### Actions réutilisables (`uses:`) et cache Maven

En **GitLab CI**, on choisit souvent une image Docker pré-équipée (ex. `maven:3.9-eclipse-temurin-25`) et on déclare le cache manuellement sur `.m2/repository` :

```yaml
# GitLab CI
build:
  image: maven:3.9-eclipse-temurin-25
  variables:
    MAVEN_OPTS: "-Dmaven.repo.local=$CI_PROJECT_DIR/.m2/repository"
  cache:
    key:
      files:
        - pom.xml
    paths:
      - .m2/repository
  script:
    - mvn -B verify
```

En **GitHub Actions**, le runner `ubuntu-latest` est une VM : on compose des étapes (`steps`) avec des **Actions** (`uses:`) ou des commandes shell (`run:`). L'action `actions/setup-java@v4` avec `cache: maven` gère automatiquement :
1. l'installation du JDK (`temurin` 25),
2. le calcul de la clé de cache à partir du hash de `pom.xml`,
3. la restauration au début du job (`Cache restored from key` ou `cache is not found`) et la sauvegarde en post-step dans `~/.m2/repository`.

```yaml
# GitHub Actions
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '25'
          cache: maven
      - run: mvn -B verify
```

> **Équivalence clé** : `uses:` (GitHub Actions) ≈ `component` / `include` / `image:` (GitLab CI), et `run:` ≈ `script:`.

---

## 3. Matrice de jobs (`strategy.matrix` vs `parallel:matrix`) (Étapes 6 et 7)

En **GitLab CI**, on duplique un job sur plusieurs valeurs de variables avec `parallel:matrix` :

```yaml
# GitLab CI
build:
  parallel:
    matrix:
      - JAVA_VERSION: ["21", "25"]
  image: maven:3.9-eclipse-temurin-$JAVA_VERSION
  script:
    - mvn -B verify
```

En **GitHub Actions**, on utilise `strategy.matrix` et on injecte la variable via la syntaxe d'expression `${{ matrix.<nom> }}` :

```yaml
# GitHub Actions
jobs:
  build:
    name: build (${{ matrix.java }})
    runs-on: ubuntu-latest
    strategy:
      fail-fast: false
      matrix:
        java: ['21', '25']
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: ${{ matrix.java }}
          cache: maven
      - run: mvn -B verify
```

| Aspect | GitLab CI | GitHub Actions |
| --- | --- | --- |
| Syntaxe de matrice | `parallel: matrix:` (liste de dictionnaires de variables d'env) | `strategy: matrix:` (dictionnaire de listes) |
| Accès à la variable | Variable shell `$JAVA_VERSION` | Expression YAML `${{ matrix.java }}` |
| Comportement en cas d'échec d'une branche | Les autres branches continuent de tourner par défaut | **`fail-fast: true` par défaut** : l'échec d'une branche annule toutes les autres ! Il faut poser `fail-fast: false` pour obtenir le comportement GitLab CI |
| Nom des jobs générés | `build: [21]`, `build: [25]` | `build (21)`, `build (25)` (personnalisable avec `name:`) |
| Typage des valeurs | Toujours des chaînes (variables d'env) | Typé YAML (`25` entier vs `'25'` chaîne — mieux vaut mettre des guillemets `'21'`, `'25'` pour les comparaisons `if: matrix.java == '25'`) |

---

## 4. Artifacts et conditions d'étape (`upload-artifact` + `if:` vs `artifacts:`) (Étapes 8 à 10)

En **GitLab CI**, les artifacts sont un bloc déclaratif directement sur le job, et ils sont automatiquement téléchargés par les jobs des stages suivants :

```yaml
# GitLab CI
build:
  script:
    - mvn -B verify
  artifacts:
    name: "demo-cicd-jar"
    paths:
      - target/demo-cicd-*.jar
    expire_in: 1 week
```

En **GitHub Actions**, la publication et la récupération d'artifacts sont **explicites** via des actions (`actions/upload-artifact@v7` et `actions/download-artifact`) dans `steps:` :

```yaml
# GitHub Actions
      - name: Upload JAR artifact
        if: matrix.java == '25'
        uses: actions/upload-artifact@v7
        with:
          name: demo-cicd-jar
          path: target/demo-cicd-*.jar
          if-no-files-found: error
```

| Aspect | GitLab CI | GitHub Actions |
| --- | --- | --- |
| Déclaration | Bloc `artifacts: paths:` au niveau du job | Étape `uses: actions/upload-artifact@v7` dans `steps:` |
| Récupération dans un job suivant | Automatique (contrôlable via `dependencies:` ou `needs:artifacts`) | Explicite via `uses: actions/download-artifact` |
| Condition sur une étape | Pas de `if:` par ligne de `script:` (il faut un `if` bash ou un job séparé avec `rules:`) | `if:` natif sur chaque `step` (ex. `if: matrix.java == '25'`), sans `${{ }}` obligatoire |
| Unicité des noms en matrice | Chaque job de matrice a ses propres artifacts | Un même `name:` ne peut pas être uploadé deux fois dans le même workflow run (d'où le `if: matrix.java == '25'`) |
| Fichiers introuvables | Avertissement (`WARNING: ... no matching files`), job reste vert | Comportement configurable via `if-no-files-found:` (`warn` par défaut → job **vert** sans artifact ! Passer à `error` pour faire échouer le job) |

---

## 5. Badge de statut & bonus (Étape 11)

### Badge de statut dans `README.md`

- **GitLab CI** :
  ```markdown
  [![pipeline status](https://gitlab.com/<namespace>/<projet>/badges/main/pipeline.svg)](https://gitlab.com/<namespace>/<projet>/-/commits/main)
  ```
- **GitHub Actions** : un badge par fichier de workflow :
  ```markdown
  [![CI](https://github.com/<owner>/<repo>/actions/workflows/ci.yml/badge.svg)](https://github.com/<owner>/<repo>/actions/workflows/ci.yml)
  ```

### Bonus utiles (équivalences rapides)

| Besoin | GitLab CI | GitHub Actions |
| --- | --- | --- |
| Annuler le run précédent sur un nouveau push | `interruptible: true` + *Auto-cancel redundant pipelines* | `concurrency: { group: ${{ github.workflow }}-${{ github.ref }}, cancel-in-progress: true }` |
| Mettre en file d'attente (ex. déploiement) | `resource_group:` | `concurrency: { group: ..., cancel-in-progress: false }` |
| Ordonner deux jobs | `stages:` ou `needs:` | `needs: [build]` |
| Variables secrètes | *Settings > CI/CD > Variables* → `$MY_SECRET` | *Settings > Secrets and variables > Actions* → `${{ secrets.MY_SECRET }}` |
| Exécution sur plusieurs OS | Runners dédiés sélectionnés par `tags: [linux]` / `tags: [windows]` | `strategy.matrix.os: [ubuntu-latest, windows-latest]` + `runs-on: ${{ matrix.os }}` |

---

## 6. Antisèche express (GitLab CI → GitHub Actions)

```text
.gitlab-ci.yml              ──►  .github/workflows/<nom>.yml
workflow:rules / rules      ──►  on: (push, pull_request, ...)
image: + tags:              ──►  runs-on: ubuntu-latest (+ container: optionnel)
(clone auto)                ──►  uses: actions/checkout@v4
script:                     ──►  steps: -> run:
cache: key / paths          ──►  actions/setup-java (cache: maven) ou actions/cache
parallel: matrix            ──►  strategy: matrix + fail-fast: false
$VAR                        ──►  ${{ matrix.var }} / ${{ env.VAR }}
artifacts: paths            ──►  uses: actions/upload-artifact@v7 (if-no-files-found: error)
CI_JOB_TOKEN                ──►  GITHUB_TOKEN + permissions:
```

---

## 7. TP 08 — Tests, Quality Gate, Rapports et Rulesets

### Qualité dans le build (`mvn -B verify`)

Que l'on soit sur **GitLab CI** ou **GitHub Actions**, la bonne pratique est identique : les seuils et règles d'analyse statique (**JaCoCo**, **Checkstyle**, **SpotBugs**) vivent dans `pom.xml` (phase `verify`). Le pipeline se contente de lancer `mvn -B verify` → le verdict local est **strictement identique** au verdict CI.

### Rapport de tests JUnit (`dorny/test-reporter` vs `artifacts:reports:junit`)

En **GitLab CI**, l'affichage des tests JUnit dans la Merge Request est **natif** :

```yaml
# GitLab CI
build:
  script:
    - mvn -B verify
  artifacts:
    when: always
    reports:
      junit: target/surefire-reports/*.xml
```

En **GitHub Actions**, il n'y a pas de parseur JUnit natif : on ajoute une étape avec une Action communautaire **pinnée par commit SHA** (`dorny/test-reporter`), et on lui accorde `checks: write` :

```yaml
# GitHub Actions
jobs:
  build:
    permissions:
      contents: read
      checks: write
      issues: write
    steps:
      # ...
      - uses: dorny/test-reporter@d1b5dff021aa968b288b02285a8bf47471c5928a  # v3.2.0
        if: always()
        with:
          name: Tests (JDK ${{ matrix.java }})
          path: target/surefire-reports/*.xml
          reporter: java-junit
```

> **Piège classique GitHub Actions** : un bloc `permissions:` défini au niveau d'un `job` **écrase** celui du workflow (il ne fusionne pas). Il faut donc répéter `contents: read`, sinon `actions/checkout` échoue !

### Conditions d'étape et alerte sur échec de `main`

| Besoin | GitLab CI | GitHub Actions |
| --- | --- | --- |
| Exécuter même si l'étape précédente échoue | `when: always` (sur le job / `artifacts:`) ou `after_script:` | `if: always()` sur le `step` |
| Exécuter uniquement en cas d'échec | `when: on_failure` | `if: failure()` sur le `step` |
| Filtrer sur la branche `main` | `rules: - if: '$CI_COMMIT_BRANCH == "main"'` | `github.ref == 'refs/heads/main'` |
| Créer une Issue automatiquement | Nécessite un Project Access Token + `curl` / `glab` (car `CI_JOB_TOKEN` ne crée pas d'issues) | Natif avec `gh issue create`, `GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}` et `permissions: issues: write` |
| Pinner une dépendance CI de façon immuable | Image Docker par digest (`image: maven@sha256:...`) | Action par commit SHA (`uses: owner/action@<sha> # vX.Y.Z`) |

### Bloquer la fusion d'une PR/MR rouge (Rulesets vs Protected Branches)

| Concept | GitLab CI | GitHub |
| --- | --- | --- |
| Protection de `main` | *Settings → Repository → Protected branches* | *Settings → Rules → Rulesets* (cible : Default branch) |
| Interdire le push direct | *Allowed to push and merge: No one* + MR obligatoire | *Require a pull request before merging* |
| Exiger une CI verte | *Settings → Merge requests → Merge checks → Pipelines must succeed* (global au pipeline) | *Require status checks to pass* en listant **explicitement** chaque nom de job (`build (21)`, `build (25)`) |

---

## 8. TP 09 — Image Docker, Cache Buildx et GHCR

### Construire une image Docker en CI (VM native vs Docker-in-Docker)

En **GitLab CI**, un job tourne déjà dans un conteneur Docker : pour builder une image, il faut ajouter un service **Docker-in-Docker** (`docker:dind`) ou utiliser Kaniko :

```yaml
# GitLab CI
build-image:
  image: docker:27
  services:
    - docker:27-dind
  script:
    - docker login -u "$CI_REGISTRY_USER" -p "$CI_REGISTRY_PASSWORD" "$CI_REGISTRY"
    - docker build -t "$CI_REGISTRY_IMAGE:$CI_COMMIT_SHORT_SHA" .
    - docker push "$CI_REGISTRY_IMAGE:$CI_COMMIT_SHORT_SHA"
```

En **GitHub Actions**, `ubuntu-latest` est une **VM complète** avec le moteur Docker déjà actif : aucun `dind` requis. On utilise les actions officielles `docker/setup-buildx-action@v4`, `docker/login-action@v4`, `docker/metadata-action@v6` et `docker/build-push-action@v7`.

### Tableau comparatif Docker & Registry

| Concept | GitLab CI | GitHub Actions |
| --- | --- | --- |
| Moteur Docker en CI | `services: [docker:dind]` ou Kaniko | Natif sur `ubuntu-latest` + `docker/setup-buildx-action@v4` |
| Registre intégré | GitLab Container Registry (`$CI_REGISTRY` / `$CI_REGISTRY_IMAGE`, déjà en minuscules) | GitHub Container Registry (`ghcr.io`), casse à forcer en minuscules (`${GITHUB_REPOSITORY,,}`) |
| Authentification au registre | `$CI_REGISTRY_USER` / `$CI_REGISTRY_PASSWORD` (fournis d'office) | `docker/login-action@v4` avec `secrets.GITHUB_TOKEN` + `permissions: packages: write` |
| Partage d'une variable entre étapes | Persistant au sein d'un même `script:` (ou `artifacts:reports:dotenv` entre jobs) | Chaque `step` a son propre shell → `echo "VAR=val" >> "$GITHUB_ENV"`, lu via `${{ env.VAR }}` |
| Cache de couches Docker | `--cache-from` sur le registre (`type=registry`) | Cache BuildKit natif via `cache-from: type=gha` et `cache-to: type=gha,mode=max` |
| Génération des tags & labels OCI | Construit à la main (`$CI_COMMIT_SHORT_SHA`, `$CI_COMMIT_REF_SLUG`) | Automatique via `docker/metadata-action@v6` |
| Tester avant de publier | `docker build` → `docker run` + `curl` → `docker push` | `build-push-action` (`push: false`, `load: true`) → Smoke test → `login` + `build-push-action` (`push: true`, `if: github.event_name == 'push'`) |
| Publication uniquement sur `main` | `rules: - if: '$CI_COMMIT_BRANCH == "main"'` | `if: github.event_name == 'push'` (avec `on: push: branches: [main]`) |

---

## 9. TP 10 — Sécurité : Trivy, épinglage SHA, Dependabot & SBOM

### Scan de vulnérabilités d'image (Trivy vs GitLab Container Scanning)

En **GitLab CI**, le scan d'image passe souvent par le template officiel `Jobs/Container-Scanning.gitlab-ci.yml` (qui utilise Trivy sous le capot) ou un job custom avec `aquasec/trivy`, en publiant un rapport JSON (`artifacts: reports: container_scanning:`) :

```yaml
# GitLab CI
include:
  - template: Jobs/Container-Scanning.gitlab-ci.yml

container_scanning:
  variables:
    CS_IMAGE: "$CI_REGISTRY_IMAGE:$CI_COMMIT_SHORT_SHA"
```

En **GitHub Actions**, on place `aquasecurity/trivy-action` (épinglée par SHA) directement dans le job d'image **avant le `login`/`push` GHCR**, en séparant deux périmètres :
- **`vuln-type: library`** avec `exit-code: '1'` (bloquant : vos dépendances applicatives, que vous maîtrisez) ;
- **`vuln-type: os`** avec `exit-code: '0'` (rapport non bloquant : paquets système de l'image de base).

### Épinglage par SHA & mises à jour automatisées

| Concept | GitLab CI | GitHub Actions |
| --- | --- | --- |
| Référence immuable d'une brique CI | `include:` avec `ref: <sha>` ou image Docker par digest `@sha256:...` | `uses: owner/action@<sha40> # vX.Y.Z` (les tags Git sont mutables !) |
| Mises à jour automatiques de dépendances | **Renovate** (via pipeline/bot) ou intégration tierce | **Dependabot** natif via `.github/dependabot.yml` (`github-actions`, `maven`, ...) |
| Dérogation temporaire à une CVE | `.trivyignore` (daté et justifié) ou *Vulnerability Dismissal* dans l'UI GitLab | `.trivyignore` (commentaire de justification + date d'expiration `exp:YYYY-MM-DD`) |
| SBOM CycloneDX | `artifacts: reports: cyclonedx: target/bom.json` (ingéré nativement dans *Dependency List*) | `cyclonedx-maven-plugin` → `actions/upload-artifact` dans `ci.yml` (attaché à la release au TP 11) |
| Onglet Sécurité (SARIF) | *Secure → Vulnerability report* (JSON GitLab) | *Security → Code scanning* via `github/codeql-action/upload-sarif` + `permissions: security-events: write` |

---

## 10. TP 11 — Release automatisée (release-please & mur `GITHUB_TOKEN` vs GitLab CI)

### Calcul de version et Release PR (`release-please` vs `semantic-release`)

En **GitLab CI**, l'automatisation SemVer se fait souvent avec **`semantic-release`** (ou un job utilisant le mot-clé natif `release:` + `release-cli`), qui pousse directement le tag et crée la GitLab Release depuis un job de `main` :

```yaml
# GitLab CI (création de Release native sur tag)
release_job:
  stage: release
  image: registry.gitlab.com/gitlab-org/release-cli:latest
  rules:
    - if: $CI_COMMIT_TAG
  script:
    - echo "Creating release $CI_COMMIT_TAG"
  release:
    tag_name: '$CI_COMMIT_TAG'
    description: 'Release $CI_COMMIT_TAG'
```

En **GitHub Actions**, **`release-please`** maintient en continu une **Release PR** (mettant à jour `pom.xml`, `CHANGELOG.md` et `.release-please-manifest.json`) à chaque fusion en squash sur `main`. La version ne sort que lorsque l'humain fusionne cette Release PR.

### Le mur anti-boucle du jeton CI (`GITHUB_TOKEN` vs `CI_JOB_TOKEN`)

| Comportement | GitLab CI | GitHub Actions |
| --- | --- | --- |
| Pousser un commit/tag depuis la CI | `CI_JOB_TOKEN` ne peut pas pousser par défaut → on utilise un **Project Access Token** (qui, lui, déclenche les pipelines sauf `-o ci.skip`) | `GITHUB_TOKEN` peut pousser/créer PR & tags (avec `permissions: contents: write, pull-requests: write`), **mais** tout événement créé par `GITHUB_TOKEN` **ne déclenche aucun autre workflow** (anti-boucle) |
| Conséquence sur la Release PR | N/A (un PAT déclenche la CI de la MR) | La Release PR créée par `release-please` a **0 check** → il faut la fermer/rouvrir à la main (ou utiliser une GitHub App) |
| Conséquence sur le tag `vX.Y.Z` | Un tag poussé par un PAT déclenche les jobs `if: $CI_COMMIT_TAG` | Le tag créé par `GITHUB_TOKEN` ne réveille **pas** `image.yml` → on enchaîne un job `image` via `needs: release` + `if: needs.release.outputs.release_created == 'true'` dans `release.yml` |
| Passer une donnée d'un job à un autre | `artifacts: reports: dotenv:` | `jobs.<id>.outputs:` + `${{ needs.<id>.outputs.<nom> }}` |
| Attacher un fichier (SBOM) à la Release | `release: assets: links:` (URL de Package Registry / Job artifact) | `gh release upload <tag> target/bom.json` avec `GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}` |
| Release manuelle de secours | `glab release create` ou UI GitLab | `gh release create vX.Y.Z --generate-notes` (utilise le token **utilisateur**, donc déclenche `image.yml` !) |

---

## 11. TP 12 — Déploiement, Environnements, Approbation & Rollback

### Déclenchement manuel avec paramètres (`workflow_dispatch` vs `when: manual` + `inputs:`)

En **GitLab CI**, un déploiement manuel s'appuie sur `when: manual` et un `environment:` protégé (*Protected Environments* en Premium/Ultimate) :

```yaml
# GitLab CI
deploy_prod:
  stage: deploy
  environment:
    name: production
    url: https://app.example.com
  when: manual
  rules:
    - if: '$CI_COMMIT_BRANCH == "main"'
  script:
    - docker run -d --name app -p 8080:8080 "$CI_REGISTRY_IMAGE:$TAG"
```

En **GitHub Actions**, on utilise `on: workflow_dispatch:` avec `inputs:` typés, et un `environment: production` configuré avec des **Required reviewers** (gratuit sur dépôt public) :

| Concept | GitLab CI | GitHub Actions |
| --- | --- | --- |
| Déclenchement manuel paramétré | *Run pipeline* avec `variables:` / `spec: inputs:` + `when: manual` | `on: workflow_dispatch:` avec `inputs:` typés |
| Environnement protégé + approbation | *Settings → CI/CD → Protected environments* (approbation requise) | *Settings → Environments → production* (*Required reviewers* + *Deployment branches: main*) |
| Sécurité contre l'injection de script | Toujours citer `"$TAG"` en shell | **Ne jamais** interpoler `${{ inputs.tag }}` directement dans `run:` → passer par `env: TAG: ${{ inputs.tag }}` puis lire `"$TAG"` |
| Rollback | Relancer le job de déploiement d'un pipeline précédent (ou *Environments → Rollback*) | Relancer `workflow_dispatch` en passant le tag immuable précédent (`1.0.1`) |
| Traçabilité | Historique dans *Operate → Environments* | Onglet *Deployments* + Issue automatique (`gh issue create`) |
