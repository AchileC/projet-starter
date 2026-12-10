## TP 07

### Étapes 4 et 5 — Premier workflow et cache Maven

| Run     | Heure | Durée | Lien du run |
| ------- | ----- | ----- | ----------- |
| prévu   | 12:41 | 45 s  | —           |
| 1er run | 13:52 | 18 s  | https://github.com/AchileC/projet-starter/actions/runs/48064048956/attempts/1 |
| 2e run  | 13:55 | 18 s  | https://github.com/AchileC/projet-starter/actions/runs/48064048956/attempts/2 |

- Écart avec la prédiction : le job n'a pris que 18 s au lieu des 45 s prévues (JDK 25 déjà pré-installé sur le runner `ubuntu-latest` et peu de dépendances Maven ; `Build and test` est passé de 12 s à 10 s entre le 1er et le 2e run).
- Cache 1er run : `maven cache is not found`
- Cache 2e run : `Cache restored from key: setup-java-Linux-x64-maven-d487742443d557c93d7fb93a80484cbf4450c57ce808688bc68ea41629cddc6f`

### Étape 7 — Matrice JDK 21/25 et échec `maven.compiler.release=25`

- Prédiction : avec `maven.compiler.release` à `25`, la branche `build (21)` va échouer à la compilation (`release version 25 not supported`), tandis que `build (25)` va continuer de compiler et passer au vert grâce à `fail-fast: false`.
- Message d'erreur exact de `build (21)` :
  ```text
  [ERROR] Failed to execute goal org.apache.maven.plugins:maven-compiler-plugin:3.15.0:compile (default-compile) on project demo-cicd: Fatal error compiling: error: release version 25 not supported -> [Help 1]
  ```
- Branche qui compile encore : `build (25)` (vert, car `fail-fast: false` ne l'a pas annulée ; prédiction confirmée).

### Étapes 9 et 10 — Artifact JAR et `if-no-files-found`

- Prédiction : l'artifact téléchargé répondra `{"version":"0.1.0-SNAPSHOT"}` sur `/version` ; sans `if-no-files-found: error` sur un chemin inexistant, l'upload émettra un simple avertissement (`warn` par défaut), le job restera **vert**, et aucun artifact ne sera attaché au run.
- Réponse `/version` de l'artifact téléchargé : `{"version":"0.1.0-SNAPSHOT"}`
- Upload sur chemin inexistant (sans `if-no-files-found: error`) :
  ```text
  Warning: No files were found with the provided path: dossier-inexistant/*.jar. No artifacts will be uploaded.
  ```
  Le job reste **vert** (`success`) et le run contient **0 artifact** (prédiction confirmée).

---

## TP 08

### Étapes 2, 6 et 8 — Évolution de la couverture JaCoCo

| Moment  | Tests | Couverture `Version` | Couverture `App` |
| ------- | ----- | -------------------- | ---------------- |
| étape 2 | 4     | 72 % (91/126)        | 0 % (0/103)      |
| étape 6 | 7     | 75,7 % (103/136)     | 0 % (0/103)      |
| étape 8 | 8     | 81,6 % (111/136)     | 0 % (0/103)      |

### Étape 7 — Seuil JaCoCo (80 % sur `Version`)

- Prédiction : le build va **échouer**, car la couverture d'instructions de `Version` à l'étape 6 est de `75,7 %` (< `80 %`).
- Verdict JaCoCo :
  ```text
  [WARNING] Rule violated for class org.sebsy.cicd.Version: instructions covered ratio is 0.75, but expected minimum is 0.80
  ```
  (prédiction confirmée ; après ajout du test sur les versions négatives à l'étape 8, la couverture passe à `81,6 %` et `All coverage checks have been met.`)

### Étape 12 — Défaut SpotBugs en PR

- Prédiction : la PR `test/spotbugs-fail` va échouer sur SpotBugs (`ES_COMPARING_PARAMETER_STRING_WITH_EQ`), avec le même verdict qu'en local, et sans ouvrir d'Issue.
- Ligne `[ERROR]` SpotBugs :
  ```text
  [ERROR] High: Comparison of String parameter using == or != in org.sebsy.cicd.Version.parse(String) [org.sebsy.cicd.Version] At Version.java:[line 22] ES_COMPARING_PARAMETER_STRING_WITH_EQ
  ```
- Lien du run rouge : https://github.com/AchileC/projet-starter/actions/runs/48077142078 (0 Issue ouverte, étape `Open issue on main failure` ignorée — prédiction confirmée).

### Étape 18 — Ruleset sur `main` et PR bloquée

- Prédiction : en retirant le test `negative_number_is_rejected` (ajouté à l'étape 8), la couverture `Version` va repasser à `75,7 %` (< `80 %`), les deux checks requis `build (21)` et `build (25)` vont passer au rouge, et le bouton de fusion sera **désactivé / bloqué** par le ruleset de `main`.
- Texte exact de la zone de fusion de la PR :
  ```text
  Required checks failing
  Fix the failing required checks.
  ```
  Le bouton de fusion est bloqué par le ruleset tant que `build (21)` et `build (25)` sont rouges (prédiction confirmée).

---

## TP 09

### Étapes 3, 5, 7 et 12 — Mesures Docker et GHCR

| Mesure                                        | Valeur |
| --------------------------------------------- | ------ |
| taille de `demo-cicd:local` (étape 3)         | 443 MB |
| taille de `maven:3.9-eclipse-temurin-25`      | 694 MB |
| contexte avant `.dockerignore` (étape 5)      | 14.42 kB |
| contexte après `.dockerignore`                | 7.43 kB |
| premier build en CI (étape 7)                 | 2 min 01 s (build: 102 s) |
| second build en CI                            | 39 s (build: 16 s)        |
| visibilité du paquet à sa création (étape 12) | Public (pull anonyme OK : `/health` = `{"status":"UP"}`, `/version` = `{"version":"0.1.0-SNAPSHOT"}`) |

### Étape 4 — Cache de couches Docker (`App.java` vs `pom.xml`)

- Prédiction modification `App.java` : la première instruction non `CACHED` sera `COPY src ./src` (puis `RUN mvn -B clean package -DskipTests`) ; `COPY pom.xml .` et `RUN mvn -B dependency:go-offline` resteront `CACHED`.
- Prédiction modification `pom.xml` : la première instruction non `CACHED` sera `COPY pom.xml .`, ce qui invalidera aussi `RUN mvn -B dependency:go-offline` et toutes les couches suivantes.
- Lignes `[build …]` après modif `App.java` (prédiction confirmée) :
  ```text
  #11 [build 2/6] WORKDIR /app — CACHED
  #10 [build 3/6] COPY pom.xml . — CACHED
  #12 [build 4/6] RUN mvn -B dependency:go-offline — CACHED
  #13 [build 5/6] COPY src ./src
  #14 [build 6/6] RUN mvn -B clean package -DskipTests
  ```
- Lignes `[build …]` après modif `pom.xml` (prédiction confirmée) :
  ```text
  #10 [build 2/6] WORKDIR /app — CACHED
  #11 [build 3/6] COPY pom.xml .
  #12 [build 4/6] RUN mvn -B dependency:go-offline
  #13 [build 5/6] COPY src ./src
  #14 [build 6/6] RUN mvn -B clean package -DskipTests
  ```

### Étape 9 — Échec volontaire du smoke test (`HEALTH=down`)

- Prédiction : avec `-e HEALTH=down`, `/health` répondra 503 (`DOWN`), l'étape `Smoke test` affichera les logs du conteneur + `::error::/health KO` et échouera, et aucune étape suivante (login/push GHCR) ne s'exécutera.
- Fin du log de l'étape `Smoke test` (prédiction confirmée, aucune étape GHCR exécutée après) :
  ```text
  Run docker run -d --name app -e HEALTH=down -p 8080:8080 "$IMAGE:ci"
  6c29e46f30c934f7285ebede5629b5790b0ec46a00f8e8a9ef99e44e6cb1d938
  curl: (22) The requested URL returned error: 503
  Error: /health KO
  Error: Process completed with exit code 1.
  ```

### Étape 11 — Tags publiés sur GHCR

- Tags présents : `latest`, `sha-9870d2b`, `main`
- Tags qui désigneront une autre image à la prochaine fusion sur `main` : `main` et `latest` (tags mobiles, contrairement à `sha-9870d2b` qui reste figé sur ce commit).

---

## TP 10

### Étape 1 — SHA de commit de `aquasecurity/trivy-action` (`v0.36.0`)

```text
a9c7b0f06e461e9d4b4d1711f154ee024b8d7ab8	refs/tags/v0.36.0
ed142fd0673e97e23eac54620cfb913e5ce36c25	refs/tags/v0.36.0^{}
```

- La ligne qui désigne le **commit** est la seconde (`refs/tags/v0.36.0^{}` → `ed142fd0673e97e23eac54620cfb913e5ce36c25`) ; la première désigne l'objet tag annoté.

### Étape 2 — Premier scan Trivy (`log4j-core` 2.14.1)

- Prédiction : Trivy va détecter **CVE-2021-44228** (Log4Shell, `CRITICAL`) sur `org.apache.logging.log4j:log4j-core` `2.14.1` et bloquer le job avant `Log in to GHCR`.
- Ligne complète de la CVE la plus grave (prédiction confirmée) :
  ```text
  org.apache.logging.log4j:log4j-core | CVE-2021-44228 | CRITICAL | fixed | 2.14.1 | 2.15.0, 2.12.2, 2.3.1 | https://avd.aquasec.com/nvd/cve-2021-44228
  ```
- Total de vulnérabilités `HIGH`/`CRITICAL` annoncées par Trivy : **6** (`3` dans `ubuntu 24.04` + `3` dans `app/app.jar` : `CVE-2021-44228`, `CVE-2021-45046`, `CVE-2021-45105`).

### Étape 5 — Après mise à jour de `log4j` (`2.26.1`)

- Prédiction : les 3 CVE `log4j` vont disparaître (`vuln-type: library` vert = 0 CVE), mais les **3 vulnérabilités** `HIGH`/`CRITICAL` du système de l'image de base (`ubuntu 24.04` dans `eclipse-temurin:25-jre-noble`) vont subsister.
- Vulnérabilités subsistantes : 3 CVE appartenant au **système de l'image de base** (`ubuntu 24.04`), séparées en rapport non bloquant (`vuln-type: os`, `exit-code: '0'`).

### Étape 13 — SBOM CycloneDX (`target/bom.json`)

- Ligne `purl` de `log4j-core` dans `target/bom.json` :
  ```json
  "purl" : "pkg:maven/org.apache.logging.log4j/log4j-core@2.26.1?type=jar",
  ```
- Nombre de composants : **2** (`log4j-core` et `log4j-api`). JUnit en est écarté car sa dépendance est déclarée avec `<scope>test</scope>` dans `pom.xml` (non embarquée dans la livraison).

---

## TP 11

### Étapes 4 à 6 — Calcul de version par release-please

| PR fusionnée | Version attendue (heure) | Version proposée |
| ------------ | ------------------------ | ---------------- |
| `fix: …`     | `0.1.1` (09:35)          | `0.1.1`          |
| `feat: …`    | `0.2.0` (09:35)          | `0.2.0`          |
| `feat!: …`   | `1.0.0` (09:35)          | `1.0.0`          |

### Étapes 7 et 8 — Checks de la Release PR et mur du `GITHUB_TOKEN`

- Prédiction (09:35) : **0 check** sur la Release PR créée par `release-please` (jeton `GITHUB_TOKEN`), puis **3 checks** (`build (21)`, `build (25)`, `image`) après fermeture et réouverture manuelle.
- Constat avant réouverture (étape 7) : **0/2** checks lancés (`build (21)` et `build (25)` restent en *Expected — Waiting for status to be reported*).
- Constat après réouverture (étape 8) : **3 checks** déclenchés (`build (21)`, `build (25)`, `image`) — prédiction confirmée.

### Étape 9 — Première Release, CHANGELOG et non-déclenchement d'`image.yml`

- Tag créé : `v1.0.0`
- Trois premières lignes de `CHANGELOG.md` :
  ```markdown
  # Changelog

  ## [1.0.0](https://github.com/AchileC/projet-starter/compare/v0.1.0...v1.0.0) (2026-12-10)
  ```
- `image.yml` lancé sur ce tag ? **Non** (`image.yml` ne s'est lancé que sur `push` vers `main`, pas sur le tag `v1.0.0`), car le tag a été poussé par le **`GITHUB_TOKEN`**.

### Étape 14 — Release manuelle (`v0.0.1-test`) vs `CHANGELOG.md`

- Première section des notes générées par `gh release create --generate-notes` : *(à coller)*
- Ce que le `CHANGELOG.md` de release-please porte en plus : *(à compléter)*

---

## TP 12

### Étape 3 — Environnement protégé `production` et approbation manuelle

- Texte affiché en attente d'approbation : *(à coller depuis l'onglet Actions)*
- Qui pourrait approuver à ma place d'après les réglages de `production` : **personne d'autre** (seul `AchileC` est configuré en *required reviewer*).

### Étapes 6 et 7 — Déploiement, preuve `/version` et rollback

- Déploiement dernière version (`1.0.2`, heure : *(à compléter)*) : *(sortie `/version` à coller)*
- Rollback version précédente (`1.0.1`, heure : *(à compléter)*) : *(sortie `/version` à coller)*
- Durée du rollback (du clic sur *Run workflow* au vert) : *(à compléter)*

### Étapes 8 et 9 — Panne simulée (`HEALTH=down`) et retour arrière

- Message d'échec de la sonde : *(à coller)*
- Prédiction (heure : *(à compléter)*) : relancer `deploy.yml` sur `1.0.2` (ou `1.0.1`) avec `HEALTH=up`, temps estimé : ~45 s (approbation incluse).
- Temps réel de retour : *(à compléter)*

### Étape 10 — Post-mortem

| Détecté à | Par | En (s) | Run de retour |
| --------- | --- | ------ | ------------- |
|           |     |        |               |
