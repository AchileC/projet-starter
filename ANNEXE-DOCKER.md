# Annexe — Docker : installer, régler, dépanner

Cette annexe accompagne chaque TP qui demande Docker. Elle dit comment l'installer, quoi
régler, et quoi faire quand une commande échoue. Ce qui est propre au TP (services, ports, mots de
passe) est dans son énoncé, et dans le `README.md` du dossier `env/` quand l'archive en a un.

## 1. Installer

| Système | Ce qu'il faut installer |
| --- | --- |
| Windows 10 (22H2) ou 11 | WSL 2 et Ubuntu d'abord (ci-dessous), puis Docker Desktop avec le moteur **WSL 2** (choix proposé par l'installateur). WSL doit être en version 2.1.5 ou plus : `wsl --version` dans PowerShell, `wsl --update` sinon. |
| macOS | Docker Desktop, en choisissant la version de votre processeur (Apple Silicon ou Intel). |
| Linux | Docker Engine et le plugin Compose depuis le dépôt de Docker pour votre distribution (docs.docker.com/engine/install) : paquets `docker-ce` et `docker-compose-plugin`, pas le `docker.io` du dépôt de la distribution, souvent périmé. |

**Sous Windows, installez d'abord WSL et Ubuntu**, avant Docker Desktop. Docker Desktop a besoin de
WSL 2 pour son moteur, et les TP se font dans un terminal Ubuntu : les scripts, `./mvnw`, les chemins
et les droits y sont ceux de la salle et des corrigés. Dans PowerShell lancé en administrateur :

```powershell
wsl --install Ubuntu-26.04     # WSL 2 et la dernière Ubuntu LTS ; redémarrez si on vous le demande
wsl --list --verbose           # la colonne VERSION doit indiquer 2
wsl --set-default Ubuntu-26.04
```

Au premier lancement, Ubuntu demande un nom d'utilisateur et un mot de passe : choisissez-les, ce
sont ceux que `sudo` vous redemandera. Si vous avez déjà une Ubuntu plus ancienne sous WSL, gardez-la
pour vos projets en cours et installez la 26.04 à côté. Installez ensuite Docker Desktop, puis
activez Ubuntu dans son intégration WSL (section 2). Vous n'installez pas Docker Engine dans Ubuntu :
c'est Docker Desktop qui fournit les commandes `docker` à la distribution.

Prenez une version récente de Docker. Sous Linux, ajoutez-vous au groupe `docker` pour ne pas taper `sudo` à
chaque commande, puis fermez votre session et rouvrez-la :

```bash
sudo usermod -aG docker $USER
```

Vérifiez ensuite, dans le terminal que vous utiliserez en TP (Ubuntu sous Windows) :

```bash
docker --version
docker compose version
docker run --rm hello-world
```

Les trois doivent répondre. La troisième télécharge une petite image et affiche
`Hello from Docker!` : si elle passe, le moteur fonctionne.

## 2. Régler une fois

- **Docker Desktop doit être lancé** avant toute commande. Il n'a pas besoin d'être ouvert au
  premier plan, mais son icône doit indiquer que le moteur tourne.
- **Windows** : si vous travaillez dans une distribution WSL (Ubuntu), activez-la dans
  *Settings → Resources → WSL integration*. Gardez vos projets dans le système de fichiers Linux
  (`~/…`) plutôt que sous `/mnt/c/…` : les volumes y sont beaucoup plus rapides.
- **Mémoire** : 4 Go pour Docker suffisent aux TP. Si un service s'arrête sans message, regardez
  d'abord la mémoire allouée. Sous macOS, elle se règle dans *Settings → Resources*. Sous Windows avec
  WSL 2, c'est Windows qui la fixe : ajoutez `memory=4GB` sous `[wsl2]` dans le fichier
  `%UserProfile%\.wslconfig`, puis lancez `wsl --shutdown`.
- **Commande** : on écrit `docker compose` (avec une espace), pas `docker-compose`. L'ancienne
  commande n'est plus maintenue.

## 3. Les commandes du quotidien

Toutes se lancent depuis le dossier qui contient le `compose.yaml` du TP. `db` est ici le nom du
service : remplacez-le par celui de votre `compose.yaml` (`mariadb` aux TP du cours Spring Boot,
projet Bestioles, où c'est l'application qui démarre et arrête la base ; un `down -v` se lance alors
application arrêtée).

```bash
docker compose up -d          # démarrer les services, en arrière-plan
docker compose ps             # état des services : running, healthy, exited
docker compose logs -f db     # suivre les journaux d'un service (Ctrl+C pour sortir)
docker compose exec db bash   # ouvrir un terminal dans le conteneur
docker compose stop           # arrêter sans rien perdre
docker compose start          # relancer ce qui a été arrêté
docker compose down           # supprimer les conteneurs ; un volume nommé garde les données
docker compose down -v        # tout supprimer, données comprises
```

`down -v` efface les volumes, donc la base et tout ce que vous y avez écrit. C'est aussi le moyen
simple de rejouer les scripts d'initialisation : ils ne s'exécutent que sur un volume vide.

**Sans volume nommé, `down` suffit à perdre la base.** Quand le `compose.yaml` ne déclare aucun
volume, comme aux TP du cours Spring Boot (projet Bestioles), l'image range ses données dans un
volume anonyme. Après un `down`, le conteneur suivant en reçoit un neuf, vide, et l'ancien reste sur
le disque, orphelin. Pour arrêter sans rien perdre : `stop`. Pour repartir de zéro : `down -v`, qui
supprime aussi le volume ; les orphelins d'anciens `down` se nettoient comme le dit le tableau de
dépannage.

**`docker compose` ou `docker` ?** `docker compose` travaille sur le projet décrit par le
`compose.yaml` du dossier courant et désigne un conteneur par son **service** (`db`). `docker`
travaille sur un conteneur ou une image, où que vous soyez, et le désigne par son **nom** ou son
identifiant, que donne `docker ps` : celui que fixe `container_name` dans le `compose.yaml`
(`data-access-db` au module Accès aux données), sinon `<dossier>-<service>-1`.

Les exemples ci-dessous sont ceux du module Accès aux données (service `db`, conteneur
`data-access-db`, base `compta`) : remplacez ces noms par ceux de votre TP.

| Besoin | Commande |
| --- | --- |
| Lancer une commande dans un service qui tourne | `docker compose exec db mariadb -uroot -p` |
| La même chose, sans être dans le dossier du `compose.yaml` | `docker exec -it data-access-db mariadb -uroot -p` |
| Envoyer un fichier SQL sur l'entrée de la commande | `docker compose exec -T db mariadb -uroot -p<mot de passe> compta < script.sql` |
| Lancer un conteneur jetable du service, à côté de celui qui tourne | `docker compose run --rm db bash` |
| Lancer un conteneur à partir d'une image, sans `compose.yaml` | `docker run --rm -it mariadb:12.3 bash` |

`exec` entre dans un conteneur **déjà démarré** ; `run` en **crée** un nouveau. `-it` ouvre un
terminal interactif (`docker compose exec` le fait d'office) ; `-T` le désactive, ce qu'il faut
pour rediriger un fichier avec `<`. Pour le nom exact d'un conteneur et les identifiants de votre
TP, voyez son énoncé ou le `README.md` de `env/`.

## 4. Quand ça ne marche pas

| Message ou symptôme | Cause | Que faire |
| --- | --- | --- |
| `Cannot connect to the Docker daemon at unix:///var/run/docker.sock. Is the docker daemon running?` | Le moteur ne tourne pas | Lancer Docker Desktop, ou `sudo systemctl start docker` sous Linux |
| `open //./pipe/dockerDesktopLinuxEngine: The system cannot find the file specified.` | Docker Desktop n'est pas démarré (Windows) | Le lancer, attendre que le moteur soit prêt, relancer la commande |
| `permission denied while trying to connect to the Docker daemon socket` | Linux : vous n'êtes pas dans le groupe `docker` | `usermod` ci-dessus, puis fermer et rouvrir la session |
| `Bind for …:3306 failed: port is already allocated` | Un autre conteneur occupe le port. Un programme installé sur le poste (un MariaDB ou MySQL local) le bloque aussi, avec un message différent | `docker ps` pour trouver le conteneur et l'arrêter ; sinon arrêter le service local |
| Le service reste `starting` ou `unhealthy` | Il n'a pas fini de démarrer, ou il échoue | Attendre 15 à 30 s, puis lire `docker compose logs db` |
| Les données ou le schéma ne correspondent pas à l'énoncé | Le volume vient d'un TP précédent | `docker compose down -v`, puis `up -d` |
| Le disque se remplit | Images et volumes des TP passés | `docker system df` pour voir ; `docker compose down -v` dans le dossier de chaque ancien TP, ou `docker image prune -a` et `docker volume prune -a`, qui suppriment tout ce qu'aucun conteneur n'utilise |

Si le problème persiste, notez la commande lancée et la sortie complète, puis posez-moi la question
avec les deux : un message d'erreur recopié en entier fait gagner plus de temps qu'une description.
