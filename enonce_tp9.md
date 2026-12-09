# TP 09 — Image Docker → GHCR

> Module CI/CD — Git, GitHub Actions & Docker · Durée estimée : 1h30 · Niveau : avancé

## Objectifs d'apprentissage

À l'issue de ce TP, vous êtes capable de :

- écrire un `Dockerfile` multi-étage qui ne livre que le nécessaire, et qui ne tourne pas en root ;
- ordonner les instructions pour que le cache de couches serve à quelque chose ;
- construire l'image dans la CI, la démarrer et vérifier qu'elle répond avant de la publier ;
- publier sur GHCR avec des tags qui disent ce que l'image contient.

## Contexte

Le jar du TP 07 suppose un JDK installé, une variable d'environnement bien mise et un `java` dans
le `PATH`. L'image, elle, embarque son exécution : c'est l'unité qu'on déploie, qu'on scanne au
TP 10 et qu'on fait revenir en arrière au TP 12.

## Prérequis

- TP 08 terminé.
- Docker fonctionnel sur votre poste (`docker run --rm hello-world`) pour les étapes 2 à 5 et 12 :
  la prédiction de cache et les mesures se font sur votre machine. La partie CI (étapes 6 à 11) n'en
  a pas besoin. Sur un poste d'école sans Docker, faites la partie locale en binôme sur un poste qui
  l'a. Docker absent de votre poste, ou une commande `docker` qui échoue : voir `ANNEXE-DOCKER.md`,
  jointe à l'archive de ce TP (installation, réglages, messages d'erreur courants).

## Instructions

Ce TP demande quatre notes dans `journal.md`, à la racine du dépôt comme aux TP précédents. Dans
chacune, vous écrivez trois lignes au plus : la prédiction, ce que la consigne demande de noter, et
l'écart en une phrase si la prédiction était fausse ; ce que vous collez ne compte pas. Un tableau
compte pour une note. Des puces suffisent : la rédaction n'est pas jugée.

### 1 — L'image, en local (25 min)

1. Écrivez un `Dockerfile` à deux étages, à la racine du dépôt :
   - étage `build` sur `maven:3.9-eclipse-temurin-25`, qui copie d'abord `pom.xml`, lance
     `mvn -B dependency:go-offline`, puis copie `src` et lance `mvn -B clean package -DskipTests` ;
   - étage final sur `eclipse-temurin:25-jre-noble`, qui copie **le jar autonome**
     (`demo-cicd-*.jar`, pas `original-*.jar`), passe en utilisateur `1000:1000` et lance
     `java -jar`.
2. Construisez (`docker build -t demo-cicd:local .`), lancez (`docker run --rm -p 8080:8080
   demo-cicd:local`), appelez `/health` et `/version` : vérifiez que `/health` répond `UP`.
3. Copiez ce tableau dans `journal.md` ; il se remplit aux étapes 3, 5, 7 et 12. Relevez d'abord
   les tailles avec `docker images` : votre image finale, puis `maven:3.9-eclipse-temurin-25`.

   ```markdown
   | Mesure                                        | Valeur |
   | --------------------------------------------- | ------ |
   | taille de `demo-cicd:local` (étape 3)         |        |
   | taille de `maven:3.9-eclipse-temurin-25`      |        |
   | contexte avant `.dockerignore` (étape 5)      |        |
   | contexte après `.dockerignore`                |        |
   | premier build en CI (étape 7)                 |        |
   | second build en CI                            |        |
   | visibilité du paquet à sa création (étape 12) |        |
   ```

4. **Prédiction, puis mesure.** Modifiez une ligne de `App.java`. Avant de relancer le build, notez
   la première instruction du `Dockerfile` qui ne sera plus `CACHED` ; faites la même prédiction
   pour une modification de `pom.xml`. Relancez le build, puis modifiez `pom.xml` et relancez-le
   encore ; collez pour chacun les lignes `[build …]` de la sortie. <details> <summary>Après votre
   mesure seulement : la règle du cache</summary>

Docker relit les instructions de haut en bas et réutilise une couche tant que ni l'instruction ni
les fichiers qu'elle copie n'ont changé. À la première différence, il reconstruit cette couche et
toutes celles du dessous.
</details>

5. Ajoutez un `.dockerignore` (au minimum `target/`, `.git/`). Reconstruisez et reportez dans le
   tableau ce que le contexte de build pèse avant et après (ligne « transferring context »).

### 2 — L'image dans la CI (25 min)

6. Créez `.github/workflows/image.yml`, déclenché sur `push` vers `main` **et** sur `pull_request`,
   avec `permissions: { contents: read }` en tête comme au TP 07. Depuis le ruleset du TP 08, rien
   n'arrive sur `main` sans PR : c'est sur la PR que vous verrez le job tourner pendant tout ce TP.
   Seul le `push` sur `main` publiera (étape 10). Calculez d'abord le nom de l'image, **en
   minuscules** : Docker refuse un nom d'image qui contient une majuscule, et `github.repository`
   reprend la casse de votre compte (`Jean-Dupont/demo-cicd`).

   ```yaml
   - name: Image name
     run: echo "IMAGE=ghcr.io/${GITHUB_REPOSITORY,,}" >> "$GITHUB_ENV"
   ```

   Les étapes suivantes lisent `${{ env.IMAGE }}`. Construisez ensuite l'image avec
   `docker/setup-buildx-action@v4` et `docker/build-push-action@v7`, sans publier
   (`push: false`, `load: true`, `tags: ${{ env.IMAGE }}:ci`).
7. Ajoutez le cache de build (`cache-from: type=gha`, `cache-to: type=gha,mode=max`). Poussez deux
   fois sur la branche de votre PR et reportez les deux durées dans le tableau.

### 3 — Vérifier avant de publier (20 min)

L'ordre des étapes du job est la leçon de cette partie :

```text
build (load, sans push) ─► smoke test ─► login GHCR ─► build + push
                               │
                               └─ rouge : le job s'arrête ici, rien n'est publié
```

8. Ajoutez une étape qui démarre le conteneur construit et vérifie qu'il répond :

   ```yaml
   - name: Smoke test
     run: |
       docker run -d --name app -p 8080:8080 "$IMAGE:ci"
       for i in $(seq 1 15); do curl -fs localhost:8080/health && break || sleep 1; done
       curl -fsS http://localhost:8080/health | grep -q '"UP"' \
         || { docker logs app; echo "::error::/health KO"; exit 1; }
       docker rm -f app
   ```

   `-S` affiche l'erreur de `curl` malgré `-s`, et la branche `||` vide les journaux du conteneur
   puis arrête le job. Sans elle, l'étape échoue en silence, sur le seul code de retour de `grep`.

9. Faites échouer ce test volontairement (`HEALTH=down` passé au `docker run`), sur une branche
   et sa PR, que vous ne fusionnerez pas. Vérifiez que le job devient rouge au smoke test et que
   rien ne s'exécute après lui : c'est derrière ce point d'arrêt que la publication viendra à
   l'étape 10. Collez dans `journal.md` les dernières lignes du log de l'étape, telles quelles.
   Revenez ensuite à `HEALTH` par défaut.

### 4 — Publier sur GHCR (20 min)

10. Ajoutez la publication. Le job prend `permissions: { contents: read, packages: write }` :
    `packages: write` est le droit de pousser sur GHCR, et c'est le seul que ce job ajoute.
    Puis `docker/login-action@v4` sur `ghcr.io` avec `${{ secrets.GITHUB_TOKEN }}` (aucun PAT),
    `docker/metadata-action@v6` pour les tags (`images: ${{ env.IMAGE }}`), et `push: true`.
    Le login et le build qui publie portent `if: github.event_name == 'push'` : une PR construit
    et teste l'image, seul `main` la publie. Fusionnez la PR pour voir la publication.
11. Ouvrez l'onglet Packages du dépôt et collez dans `journal.md` les tags présents. Notez lequel
    désignera une autre image après votre prochaine fusion sur `main`.
12. Un paquet GHCR peut naître **privé**, même publié depuis un dépôt public. Ouvrez-le (onglet
    Packages, puis le paquet) et lisez sa visibilité ; si elle est privée, passez-la en public :
    Package settings → Danger Zone → Change visibility. Tirez ensuite votre image sur votre poste,
    sans `docker login` (`docker pull ghcr.io/<compte-en-minuscules>/<dépôt>:<tag>`), lancez-la,
    appelez `/version`. Reportez dans le tableau la visibilité que vous avez trouvée.

<details>
<summary>Indice — `COPY --from=build /app/target/*.jar app.jar` échoue</summary>

Le dossier `target/` contient **deux** jars depuis que le projet produit un jar autonome. Une copie
vers un fichier unique refuse deux sources : nommez le jar attendu
(`demo-cicd-*.jar`), celui qui embarque les dépendances.
</details>

## Livrables

- Le dépôt avec `Dockerfile`, `.dockerignore`, `.github/workflows/image.yml`, et une image publiée
  sur GHCR portant au moins un tag de SHA.
- `journal.md`, à la racine du dépôt, quatre notes : le tableau des étapes 3, 5, 7 et 12 ; vos
  deux prédictions de cache et les lignes collées (étape 4) ; la fin du log du smoke test rouge
  (étape 9) ; les tags collés et celui qui bougera (étape 11).

**Terminé quand** : `docker pull` de votre image, sans authentification, depuis une autre machine,
démarre un service qui répond `{"status":"UP"}`, et le tableau de `journal.md` est rempli.

## Pour aller plus loin (optionnel)

- Passez l'étage final sur une image `distroless`. Qu'est-ce qui cesse de fonctionner, et pourquoi
  est-ce plutôt une bonne nouvelle ?
- Ajoutez un service Postgres au job (`services: postgres:18`) et écrivez un test d'intégration qui
  s'y connecte : c'est la forme qu'aura votre projet d'études.
