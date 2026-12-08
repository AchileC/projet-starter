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
