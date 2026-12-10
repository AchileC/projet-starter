# TP 12 — Déploiement, approbation & rollback

> Module CI/CD — Git, GitHub Actions & Docker · Durée estimée : 1h30 · Niveau : avancé

## Objectifs d'apprentissage

À l'issue de ce TP, vous êtes capable de :

- protéger un déploiement par un environnement GitHub avec approbation manuelle ;
- déployer une version **immuable** et prouver laquelle tourne ;
- provoquer une panne, la détecter par une sonde, et revenir à la version précédente ;
- mesurer le temps qu'a pris ce retour en arrière.

## Contexte

Le déploiement est le seul moment où votre pipeline touche des utilisateurs. Deux questions
comptent alors, et une seule se prépare à l'avance : qu'est-ce qui tourne en ce moment, et comment
revenir à ce qui marchait il y a dix minutes.

## Prérequis

- TP 11 terminé : deux versions publiées, deux images GHCR (par exemple `1.0.0` et `1.0.1`).
- Dépôt **public** : l'approbation manuelle d'un environnement n'est gratuite que là.

**La cible de déploiement est le runner lui-même**, faute de serveur. Un runner hébergé par GitHub
est une machine neuve à chaque job, détruite à la fin du job : votre conteneur disparaît avec elle.
Chaque run déploie donc **depuis zéro**, et rien ne passe d'un run à l'autre, sauf les images
stockées sur GHCR.

```text
 run n° 1, tag 1.0.1              run n° 2, tag 1.0.0
┌───────────────────────────┐    ┌───────────────────────────┐
│ machine neuve             │    │ autre machine neuve       │
│ attente d'approbation     │    │ attente d'approbation     │
│ docker run …:1.0.1        │    │ docker run …:1.0.0        │
│ sonde /health             │    │ sonde /health             │
│ /version vaut 1.0.1 ?     │    │ /version vaut 1.0.0 ?     │
└──────────── détruite ─────┘    └──────────── détruite ─────┘
```

Ce que le TP évalue, c'est la **procédure** : approbation, version immuable, sonde, retour arrière
chronométré. Contre un vrai serveur, ces gestes sont les mêmes ; seule la ligne `docker run`
change d'hôte.

## Instructions

Ce TP demande quatre notes dans `journal.md`. Dans chacune, vous écrivez trois lignes au plus : la
prédiction, ce que la consigne demande de noter, et l'écart en une phrase si la prédiction était
fausse ; ce que vous collez ne compte pas. Un tableau compte pour une note. Des puces suffisent : la
rédaction n'est pas jugée.

### 1 — L'environnement protégé (20 min)

1. Settings → Environments → créez `production`. Ajoutez-vous comme **required reviewer** et
   restreignez le déploiement à la branche `main`.
2. Créez `.github/workflows/deploy.yml`, déclenché par `workflow_dispatch` avec une entrée `tag` :
   la version à déployer, **sous la forme du tag d'image**, sans le `v` (`1.0.1`, pas `v1.0.1`).
   Permissions du workflow : `contents: read` et `packages: read`. Le job ajoute `issues: write`
   à sa propre liste, pour la dernière partie (une liste de job remplace celle du workflow :
   répétez les deux premières). Le job porte `environment: { name: production, url: … }`.
3. Lancez-le. Le job attend votre approbation : collez le texte affiché dans `journal.md`, et notez
   qui pourrait approuver à votre place d'après les réglages de `production`.

### 2 — Déployer une version, et le prouver (25 min)

4. L'étape de déploiement se connecte à GHCR (`docker/login-action`, épinglée par SHA comme au
   TP 10, avec le `GITHUB_TOKEN` ; inutile si votre paquet est public, indispensable sinon), tire
   l'image versionnée et la démarre :

   ```yaml
   - name: Déployer la version demandée
     env:
       TAG: ${{ inputs.tag }}                  # l'entrée passe par l'environnement, jamais dans le script
     run: |
       IMAGE="ghcr.io/${GITHUB_REPOSITORY,,}"  # Docker refuse les majuscules
       docker rm -f app || true                # sur un vrai serveur, l'ancienne version tourne encore
       docker run -d --name app -p 8080:8080 "$IMAGE:$TAG"
   ```

   Écrit `${{ inputs.tag }}` directement dans `run:`, le texte saisi au lancement serait collé
   dans le script avant son exécution : une entrée `1.0.1"; curl … ; echo "` y deviendrait du
   code. C'est l'injection de script, le même genre de faille que la chaîne d'approvisionnement du
   TP 10. Toutes vos étapes qui lisent `inputs.tag` passent donc par `env:`.

5. Ajoutez une **vérification après déploiement** : appeler `/health` jusqu'à 15 fois, puis
   `/version`, et faire échouer le job si la version renvoyée n'est pas celle demandée. Pour
   `/health`, reprenez la ligne du smoke test du TP 09 :

   ```bash
   curl -fsS http://localhost:8080/health | grep -q '"UP"' \
     || { docker logs app; echo "::error::/health KO"; exit 1; }
   ```

   Cette vérification fait la différence entre « le déploiement s'est terminé » et « la bonne
   version tourne ».
6. Déployez votre dernière version. Collez dans `journal.md` la sortie de `/version` (elle est dans
   le log du job) et l'heure du run.
7. Lancez un **nouveau run** avec la version précédente. Collez sa sortie de `/version` sous la
   précédente, dans la même note : les deux runs doivent prouver chacun la version qu'on leur a
   demandée. Vous venez de faire un rollback sans le nommer ainsi : notez combien de temps il a
   pris, du clic sur « Run workflow » au vert.

### 3 — La panne, puis le retour (30 min)

8. Provoquez un incident réaliste : déployez la dernière version avec la variable d'environnement
   `HEALTH=down` (`docker run -e HEALTH=down …`, à ajouter le temps de cette étape). Votre
   vérification doit faire échouer le job. Collez le message d'échec dans `journal.md`.

   > Sur un serveur, le conteneur en panne resterait en place jusqu'à votre intervention. Ici, il
   > disparaît avec le run. Faites comme s'il tournait encore : c'est la situation que vous
   > devez savoir réparer.

9. **Prédiction.** Avant de le faire, écrivez sous le message d'échec, avec l'heure, ce que vous
   allez lancer pour revenir à un service sain, et combien de temps vous pensez y passer. Puis
   faites-le (retirez `HEALTH=down` d'abord) et notez le temps réel.
10. Copiez ce post-mortem dans `journal.md` et remplissez-le. Chaque case se lit dans l'onglet
    Actions : l'heure du run rouge, l'étape du job qui a échoué, sa durée, le numéro du run de
    retour. Le symptôme et le temps de retour sont déjà dans votre note des étapes 8 et 9.

    ```markdown
    | Détecté à | Par | En (s) | Run de retour |
    | --------- | --- | ------ | ------------- |
    |           |     |        |               |
    ```

### 4 — Tracer (15 min)

11. Ajoutez une étape qui, après un déploiement réussi, ouvre une Issue
    « Déploiement `<tag>` : OK » portant le numéro du run (le tag lu dans `$TAG`, comme à
    l'étape 4). Vérifiez qu'elle s'écrit.

<details>
<summary>Indice — <code>manifest unknown</code> ou <code>denied</code> au <code>docker run</code></summary>

`manifest unknown` : ce tag n'existe pas sur GHCR. Comparez votre entrée avec l'onglet Packages ;
le plus souvent, un `v` en trop. `denied` : le paquet est privé et le job ne s'est pas connecté à
GHCR, ou la permission `packages: read` manque.
</details>

<details>
<summary>Indice — le conteneur démarre puis meurt aussitôt</summary>

`docker logs app`, placé juste après le `docker run`, donne la raison en trois lignes. Une image
construite pour une autre architecture, ou une variable d'environnement mal écrite, sont les deux
causes à vérifier en premier.
</details>

## Livrables

- Le dépôt : `deploy.yml` avec environnement protégé, vérification après déploiement, trace du
  déploiement.
- `journal.md`, à la racine du dépôt, quatre notes : le texte de l'attente d'approbation et qui
  pourrait approuver (étape 3) ; les deux sorties de `/version`, l'heure des runs et le temps du
  rollback (étapes 6 et 7) ; le message d'échec, votre prédiction datée et le temps réel de retour
  (étapes 8 et 9) ; le post-mortem (étape 10).

**Terminé quand** : l'onglet Actions montre deux runs verts sur deux versions différentes, chacun
prouvant par `/version` la version demandée ; un run rouge arrêté par votre sonde et non par votre
œil ; puis un run vert de retour sur la version saine.

## Pour aller plus loin (optionnel)

- Le support présente trois stratégies : rolling, blue-green, canary. Votre montage en
  imite-t-il une ? La réponse peut être « aucune » : dites alors ce qui lui manquerait pour devenir
  un blue-green.
- Ajoutez un second environnement `staging` sans approbation, déployé automatiquement à chaque
  release. Que devient le rôle de `production` ?
- Sur un serveur persistant, un job rouge laisserait le conteneur en panne en place. Ajoutez une
  étape `if: failure()` qui redéploie la version précédente. Quelle information lui manque, et où
  la trouver ?
