[![CI](https://github.com/AchileC/projet-starter/actions/workflows/ci.yml/badge.svg)](https://github.com/AchileC/projet-starter/actions/workflows/ci.yml)

# demo-cicd — projet de départ du module CI/CD

Service Java minimal : il sert à faire tourner une chaîne d'intégration, pas à impressionner. Vous
le récupérez au TP 07 et il vous suit jusqu'au TP 13.

## Construire et lancer

```bash
mvn -B verify                       # compile, tests, couverture JaCoCo
java -jar target/demo-cicd-0.1.0-SNAPSHOT.jar
curl -s localhost:8080/health       # {"status":"UP"}
curl -s localhost:8080/version      # {"version":"0.1.0-SNAPSHOT"} — "dev" hors du jar
```

`PORT` change le port d'écoute (par défaut `8080`). `HEALTH=down` fait répondre `/health` en **503** : c'est
l'interrupteur de panne du TP 12, qui permet de provoquer un incident sans casser le code.

## Ce qu'il contient

```
src/main/java/org/sebsy/cicd/App.java       /health (probe) et /version (quelle image tourne)
src/main/java/org/sebsy/cicd/Version.java   SemVer : parse, nextPatch, nextMinor, comparaison
src/test/java/org/sebsy/cicd/VersionTest.java   quatre tests JUnit 5 en AAA
pom.xml                                      JUnit 5.14, Surefire 3.6, Shade 3.6, JaCoCo 0.8.15
```

`mvn package` produit un **jar autonome** (`demo-cicd-*.jar`, dépendances incluses) ; le jar sans
dépendances reste à côté sous `original-demo-cicd-*.jar`. Le `Dockerfile` du TP 09 copie le premier.

## Trois choix qui vous concernent

**Compilé pour Java 21, exécuté sur 25.** Le TP 07 demande une matrice JDK 21/25 : un plancher de
compilation à 25 rendrait la branche 21 rouge sans rien apprendre. L'image de production, elle,
embarque un JRE 25.

**`log4j-core` est figé en 2.14.1, donc vulnérable.** C'est délibéré : le scan du TP 10 doit lever
une CVE réelle (Log4Shell, CVE-2021-44228) et non une alerte simulée. La correction fait partie du
TP. Ne déployez jamais ce projet en l'état ailleurs qu'en salle.

**Aucun `Dockerfile`, aucun workflow, aucun seuil de couverture, aucune analyse statique.** Ce sont
les TP 07 à 13 qui les ajoutent. Le `// TODO (TP 08)` de `Version.java` ouvre le cycle TDD.
