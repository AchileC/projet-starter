# TP 08 — Tests, TDD & quality gate

> Module CI/CD — Git, GitHub Actions & Docker · Durée estimée : 2h · Niveau : intermédiaire

## Objectifs d'apprentissage

À l'issue de ce TP, vous êtes capable de :

- écrire un test JUnit 5 lisible (Arrange / Act / Assert) et dérouler un cycle TDD complet
  rouge → vert → refactor ;
- rendre la couverture **bloquante** avec un seuil JaCoCo, et dire ce que ce seuil ne mesure pas ;
- brancher une analyse statique (Checkstyle, SpotBugs) et une règle de dépôt qui, ensemble,
  refusent la fusion d'une PR rouge ;
- faire savoir à l'équipe qu'une barrière a cédé, sans compter sur la bonne volonté de chacun.

## Contexte

Votre CI du TP 07 compile et lance les tests. Elle ne dit rien de la qualité de ce qui passe : un
test qui n'assert rien est vert, une méthode non testée ne se voit pas, et une faute de style
s'installe. On ajoute les barrières, une par une, et on vérifie que chacune sait dire non.

## Prérequis

- TP 07 terminé, workflow `ci.yml` vert sur votre dépôt public, avec ses deux checks
  `build (21)` et `build (25)`.
- `mvn -B verify` passe en local.

## Instructions

Ce TP demande quatre notes dans `journal.md`, à la racine du dépôt comme au TP 07. Dans chacune,
vous écrivez trois lignes au plus : la prédiction, ce que la consigne demande de noter, et l'écart
en une phrase si la prédiction était fausse ; ce que vous collez ne compte pas. Un tableau compte
pour une note. Des puces suffisent : la rédaction n'est pas jugée.

### 1 — Lire les tests existants (10 min)

1. Ouvrez `VersionTest.java`. Pour chacun des quatre tests, identifiez les trois temps : ce qui est
   préparé, ce qui est exécuté, ce qui est vérifié.
2. Lancez `mvn -B verify` puis ouvrez `target/site/jacoco/index.html`. Copiez ce tableau dans
   `journal.md` et remplissez sa première ligne ; les deux autres viennent aux étapes 6 et 8.

   ```markdown
   | Moment  | Tests | Couverture `Version` | Couverture `App` |
   | ------- | ----- | -------------------- | ---------------- |
   | étape 2 |       |                      |                  |
   | étape 6 |       |                      |                  |
   | étape 8 |       |                      |                  |
   ```

### 2 — Un cycle TDD, dans l'ordre (25 min)

`Version.java` porte un `// TODO (TP 08)` : la méthode `nextMajor()` n'existe pas.

3. **Rouge.** Écrivez d'abord le test : `nextMajor()` sur `1.4.2` doit produire `2.0.0`. Lancez
   `mvn -B test` et vérifiez qu'il est rouge. Une erreur de compilation compte comme rouge : tant
   que la méthode n'existe pas, c'est le rouge attendu.
4. **Vert.** Écrivez l'implémentation la plus simple qui fasse passer le test. Relancez.
5. **Refactor.** Relisez `nextPatch`, `nextMinor`, `nextMajor` : quelque chose se répète-t-il ?
   Améliorez sans changer le comportement, les tests restent verts.
6. Ajoutez deux tests aux limites : `Version.parse("0.0.0")`, et la comparaison entre `2.0.0` et
   `1.99.99`. Remplissez la ligne « étape 6 » du tableau.

### 3 — Le seuil de couverture (20 min)

7. Ajoutez l'exécution `check` du plugin JaCoCo, avec une règle sur la classe `Version` : au moins
   **80 %** d'instructions couvertes. **Prédiction**, avant de lancer : au vu de la ligne
   « étape 6 » du tableau, le build passera-t-il ? Lancez `mvn -B verify`, et collez la ligne de
   JaCoCo qui donne le verdict.
8. Ouvrez le rapport HTML et trouvez ce qui n'est pas couvert. Écrivez le ou les tests manquants
   jusqu'à passer le seuil, et remplissez la ligne « étape 8 » du tableau.
9. Vérifiez que `mvn -B verify` passe. Si le build passait déjà à l'étape 7, remontez le seuil
   jusqu'à le voir refuser une fois, puis remettez 80 % : une barrière dont on n'a jamais vu le
   refus n'est pas vérifiée.

### 4 — L'analyse statique, bloquante (30 min)

10. Copiez `checkstyle.xml`, fourni dans l'archive de ce TP, à la racine du projet — cinq règles
    d'équipe, lisibles en une minute. Ajoutez `maven-checkstyle-plugin` (version 3.6.0) lié à la
    phase `verify`, avec `<violationSeverity>warning</violationSeverity>` pour que les
    avertissements bloquent aussi.
11. Ajoutez SpotBugs (`spotbugs-maven-plugin`, version 4.10.4.1) lié à `verify`, seuil `Low`.
12. Introduisez volontairement un défaut que SpotBugs attrape (par exemple une comparaison de
    `String` avec `==`, ou un flux non fermé). Poussez sur une branche, ouvrez une PR : le check
    doit passer au rouge. Collez dans `journal.md` la ligne `[ERROR]` du log qui nomme la règle,
    et le lien vers le run. Corrigez ensuite.
13. Vérifiez que `mvn -B verify` lancé en local donne **le même verdict** que la CI. Les règles
    vivent dans le `pom.xml` : le workflow ne fait que relancer `mvn -B verify`, donc un verdict
    local différent signale une différence d'environnement à chercher.

### 5 — Prévenir l'équipe (20 min)

14. Ajoutez au workflow la publication du rapport de tests, même en échec :

    ```yaml
    jobs:
      build:
        permissions:
          contents: read
          checks: write      # dorny/test-reporter publie son rapport comme un check
        steps:
          # … checkout, setup-java, mvn -B verify …
          - uses: dorny/test-reporter@d1b5dff021aa968b288b02285a8bf47471c5928a  # v3.2.0
            if: always()
            with:
              name: Tests (JDK ${{ matrix.java }})   # obligatoire, et distinct par JDK
              path: target/surefire-reports/*.xml
              reporter: java-junit
    ```

    `name` est obligatoire : c'est le nom du check publié. Sans `${{ matrix.java }}`, les deux
    branches de la matrice publieraient deux checks du même nom et le second écraserait le premier.

    Un bloc `permissions:` posé sur un job **remplace** celui du workflow, il ne s'y ajoute pas :
    répétez `contents: read`, sinon `checkout` perd son droit de lecture.

15. Ajoutez une étape qui, **en cas d'échec sur `main` seulement**, ouvre une Issue portant le
    numéro du run (`gh issue create`,
    `if: failure() && github.ref == 'refs/heads/main' && matrix.java == '25'`). La dernière
    condition limite l'étape à une branche de la matrice : sans elle, un `main` rouge ouvre deux
    Issues par run, une par JDK.
    Provoquez un échec sur `main`, vérifiez que l'Issue s'ouvre, puis refermez-la.
16. Vérifiez l'autre moitié de la condition : cassez un test sur une branche, ouvrez une PR.
    Aucune Issue ne s'ouvre, et le run montre l'étape ignorée. Fermez la PR sans fusionner.

<details>
<summary>Indice — l'étape 15 échoue sur « GH_TOKEN not set »</summary>

`gh` lit son jeton dans l'environnement : `env: { GH_TOKEN: ${{ secrets.GITHUB_TOKEN }} }`. Et le
job doit ajouter `issues: write` à ses permissions, **sans retirer** `checks: write` ni
`contents: read` : la liste du job est complète ou elle ne vaut rien.
</details>

### 6 — La règle qui refuse la fusion (15 min)

Un check rouge se voit sur la PR, mais il n'empêche rien : le bouton « Merge » reste cliquable.
C'est la règle du dépôt qui transforme le verdict en refus.

```text
push sur la branche ─► ci.yml ─► checks build (21), build (25) ─► rouge ou vert
                                                                       │
ruleset de main : « Require status checks to pass » ◄───────────────────┘
                  build (21) et build (25) requis    ─► rouge = fusion bloquée
```

17. Settings → Rules → Rulesets → New branch ruleset. Cible : la branche par défaut. Cochez
    « Require a pull request before merging » (0 approbation : vous êtes seul) et « Require status
    checks to pass », puis ajoutez `build (21)` et `build (25)`. Ces noms doivent être écrits
    exactement comme les checks de vos PR, sinon la règle attend un check qui ne viendra jamais.
18. Ouvrez une PR qui retire un des tests ajoutés à l'étape 8. **Prédiction**, avant que le run se
    termine : que va afficher la PR, et le bouton de fusion sera-t-il actif ? Puis collez le texte
    exact de la zone de fusion de la PR.

## Livrables

- Le dépôt : `nextMajor()` implémentée et testée, seuil JaCoCo actif, Checkstyle et SpotBugs
  bloquants, rapport de tests publié, Issue automatique sur échec de `main`, ruleset actif sur
  `main`.
- `journal.md`, à la racine du dépôt, quatre notes : le tableau des étapes 2, 6 et 8 ; la
  prédiction de l'étape 7 et la ligne de JaCoCo ; la ligne SpotBugs et le lien du run rouge
  (étape 12) ; la prédiction de l'étape 18 et le texte de la zone de fusion.

**Terminé quand** : une PR verte se fusionne, et une PR qui retire un test ou casse le style passe
au rouge et affiche la fusion **bloquée** par le ruleset ; le tableau de `journal.md` a ses trois
lignes.

## Pour aller plus loin (optionnel)

- Ajoutez la barrière la moins chère : `spotless-maven-plugin` (version 3.10.4) avec
  `palantirJavaFormat`, goal `check` lié à la phase `validate`. Introduisez une accolade mal
  placée, lancez `mvn -B verify` et notez en combien de secondes le build échoue, et pourquoi
  aucun test n'a tourné. `mvn spotless:apply` corrige.
- Branchez SonarQube Cloud (gratuit sur dépôt public) et comparez ce qu'il dit du **code nouveau**
  avec votre seuil JaCoCo, qui porte sur toute la classe. Qu'est-ce que `jacoco:check` devrait
  connaître pour faire la même mesure ?
- Activez CodeQL (`github/codeql-action`, gratuit sur dépôt public) et lisez ce qu'il trouve sur
  `App.java`.
