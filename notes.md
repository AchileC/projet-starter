# Notes — GitHub Actions vs GitLab CI (TP 07)

Ce fichier est mis à jour au fil du TP 07 pour faire le pont entre **GitLab CI** (`.gitlab-ci.yml`) et **GitHub Actions** (`.github/workflows/*.yml`).

---

## 1. Vue d'ensemble et organisation des fichiers

| Concept | GitLab CI | GitHub Actions |
| --- | --- | --- |
| Emplacement du pipeline | Un fichier unique `.gitlab-ci.yml` à la racine (éventuellement découpé via `include:`) | Un ou plusieurs fichiers YAML dans `.github/workflows/` (ex. `.github/workflows/ci.yml`), chacun étant un workflow indépendant |
| Hiérarchie | `pipeline` → `stages` → `jobs` → `script` | `workflow` → `jobs` → `steps` (`uses` ou `run`) |
| Exécution des jobs par défaut | Séquentielle par `stage`, parallèle au sein d'un même `stage` | **Parallèle par défaut** entre tous les jobs d'un workflow (on ordonne avec `needs:`) |
| Clonage du dépôt | **Automatique** au début de chaque job | **Explicite** : il faut appeler `actions/checkout` dans `steps` |
| Environnement d'exécution | Conteneur Docker via `image:` (et sélection du runner via `tags:`) | Machine virtuelle complète via `runs-on: ubuntu-latest` (ou `container:` si on veut tourner dans une image Docker) |

---

*(Les sections suivantes seront ajoutées à chaque étape du TP : déclencheurs & permissions, cache Maven, matrice, artifacts, badges, etc.)*
