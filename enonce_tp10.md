# TP 10 — Sécurité : Trivy, épinglage & SBOM

> Module CI/CD — Git, GitHub Actions & Docker · Durée estimée : 1h · Niveau : avancé

## Objectifs d'apprentissage

À l'issue de ce TP, vous êtes capable de :

- scanner une image et des dépendances, et faire échouer le pipeline sur `HIGH` et `CRITICAL` ;
- distinguer ce qui se corrige (votre dépendance) de ce qui se subit (l'image de base) ;
- épingler une action par SHA et expliquer contre quoi cela protège ;
- produire un SBOM et dire à quelle question il répond.

## Contexte

Votre image du TP 09 embarque une bibliothèque de journalisation vieille de cinq ans. Personne ne
l'a remarqué : elle compile, les tests passent, l'image démarre. Log4Shell (CVE-2021-44228,
décembre 2021) a été exploité de cette façon : dans des dépendances que personne ne relisait.

## Prérequis

- TP 09 terminé : image publiée sur GHCR.
- Le projet de départ n'a pas été mis à jour : `log4j-core` y est figé en 2.14.1. C'est voulu.

## Instructions

Ce TP demande quatre notes dans `journal.md`, à la racine du dépôt. Dans chacune, vous écrivez trois
lignes au plus : la prédiction, ce que la consigne demande de noter, et l'écart en une phrase si la
prédiction était fausse ; ce que vous collez ne compte pas. Des puces suffisent : la rédaction n'est
pas jugée.

### 1 — Le scan qui trouve (20 min)

1. Ajoutez au workflow d'image une étape `aquasecurity/trivy-action` qui scanne l'image
   construite, en mode rapport d'abord : `exit-code: '0'`, `severity: 'HIGH,CRITICAL'`. Placez-la
   **entre le smoke test et le login** : comme au TP 09, ce qui échoue avant le push n'atteint pas
   le registre, et une image porteuse d'une CVE critique n'a rien à y faire.

   Référencez l'action par **SHA de commit**, pas par tag ; la partie 3 dit pourquoi. Trouvez
   ce SHA vous-même :

   ```bash
   git ls-remote --tags https://github.com/aquasecurity/trivy-action 'v0.36.0*'
   ```

   La commande rend deux lignes. Collez-les dans `journal.md` et notez laquelle désigne le commit.
   Écrivez ensuite l'étape sous cette forme :

   ```yaml
   - uses: aquasecurity/trivy-action@<sha40>  # v0.36.0
   ```
2. Lisez la sortie. Collez dans `journal.md` **la ligne complète** de la CVE la plus grave
   (identifiant, paquet, version installée, version corrigée), et notez le nombre total de
   vulnérabilités que Trivy annonce.
3. Passez le scan en bloquant (`exit-code: '1'`) et vérifiez, sur la PR, que le job devient rouge
   avant le login : `log4j-core` 2.14.1 est toujours là. Cette PR ne se fusionne pas tant que le
   scan est rouge, et c'est le but.

### 2 — Corriger ce qui est à vous (15 min)

4. Montez `log4j-core` et `log4j-api` à la version courante de la branche 2 dans `pom.xml`.
   Relancez `mvn -B verify` en local, puis poussez.
5. **Prédiction**, avant que le scan finisse : repassera-t-il au vert ? Si des vulnérabilités
   subsistent, collez leurs lignes dans `journal.md` et notez à quel composant elles
   appartiennent : votre code, une dépendance transitive, ou le système de l'image de base.
6. Séparez les deux périmètres : un scan `vuln-type: library` bloquant (vos dépendances) et un
   scan `vuln-type: os` non bloquant qui publie un rapport.
7. Créez un `.trivyignore` avec une CVE, écrite comme le montre la page du support « Une
   dérogation se justifie et se date ». Relancez, vérifiez que la CVE a quitté le rapport, puis
   **supprimez** le fichier.

### 3 — Épingler la chaîne (15 min)

8. Le 19 mars 2026, d'après l'avis de sécurité publié par le projet sur GitHub, 76 des 77 tags de
   `aquasecurity/trivy-action` ont été déplacés vers un commit malveillant qui volait les secrets
   des workflows. Tout pipeline en `@master` ou `@v0` a exécuté ce code ; le vôtre, épinglé depuis
   l'étape 1, non. Épinglez maintenant de la même façon, SHA de commit et tag en commentaire,
   **toutes les actions tierces** de vos workflows (`docker/*`, `dorny/*`…). Les actions publiées
   par GitHub lui-même (`actions/*`, `github/*`) peuvent rester sur leur tag majeur : leur éditeur
   est celui de la plateforme qui exécute déjà votre pipeline.

   ```text
   uses: …@v0.36.0            uses: …@<sha40>  # v0.36.0
        │                           │
        ▼                           ▼
   tag ──► commit A           commit A (le nom EST l'empreinte du contenu)
   tag ──► commit X  (déplacé par l'attaquant : même nom, autre code)
   ```

9. Activez Dependabot sur les actions : créez `.github/dependabot.yml` avec les écosystèmes
   `github-actions` et `maven`, en hebdomadaire. Vérifiez qu'une PR arrive ou,
   à défaut, que l'onglet Insights → Dependency graph le reconnaît.
10. Relisez vos workflows (`grep -n 'uses:' .github/workflows/*.yml`) : chaque action tierce porte
    un SHA de 40 caractères et son tag en commentaire ; seules `actions/*` et `github/*` gardent un
    tag.

### 4 — Le SBOM (10 min)

11. Ajoutez le plugin CycloneDX au `pom.xml` (`org.cyclonedx:cyclonedx-maven-plugin`, version
    2.9.3), lié à la phase `package`. Lancez `mvn -B package` et ouvrez `target/bom.json`.
12. Retrouvez-y `log4j-core` et sa version. Publiez le fichier en
    artifact **du workflow `ci.yml`** : c'est lui qui lance Maven sur le runner. Le workflow d'image
    construit dans BuildKit et n'a pas de `target/` à publier : l'y brancher donnerait un job rouge
    à tous les coups. Dans `ci.yml`, publiez-le depuis la seule branche 25 de la matrice
    (`if: matrix.java == '25'`), pour la même raison qu'au TP 07 : deux artifacts d'un run ne
    peuvent pas porter le même nom. Le SBOM est produit ici ; le TP 11 l'attache à la release.
13. Le support dit que le SBOM répond à « qu'y a-t-il dans ce que je livre ? ». Collez dans
    `journal.md` la ligne `purl` de `log4j-core` dans `bom.json`, notez combien de composants votre
    livraison contient, et ce qui, dans votre `pom.xml`, en écarte JUnit.

<details>
<summary>Indice — l'envoi du rapport SARIF échoue sur « Resource not accessible by integration »</summary>

`upload-sarif` écrit dans l'onglet Security : le job doit ajouter `security-events: write` à ses
permissions, à côté de `contents: read` et `packages: write`.
</details>

<details>
<summary>Indice — Trivy ne trouve rien du tout</summary>

Vérifiez que vous scannez bien **l'image construite** (`image-ref`) et non le dépôt (`scan-type:
fs`). Et que l'image a été chargée dans le démon local (`load: true`) avant l'étape de scan.
</details>

## Livrables

- Le dépôt : scan bloquant sur les dépendances, scan OS en rapport, toutes les actions tierces
  épinglées par SHA, `dependabot.yml`, SBOM produit et publié en artifact.
- `journal.md`, à la racine du dépôt, quatre notes : les deux lignes de `git ls-remote` et
  celle du commit (étape 1) ; la ligne de CVE collée et le total (étape 2) ; votre prédiction et
  ce qui subsiste après correction (étape 5) ; la ligne `purl`, le nombre de composants du SBOM
  et ce qui écarte JUnit (étape 13).

**Terminé quand** : le pipeline est vert **après** correction, et qu'un retour à `log4j-core`
2.14.1, sur une PR que vous ne fusionnez pas, fait repasser le job au rouge avant toute
publication. Vérifiez-le : c'est la preuve que la barrière refuse.

## Pour aller plus loin (optionnel)

- Comparez le SBOM de CycloneDX avec celui que produit Trivy (`format: cyclonedx`). Que voit l'un
  que l'autre ignore ?
- Cherchez la date de publication de la CVE que vous avez corrigée et celle de la version qui la
  corrige. Combien de temps s'est-il écoulé ?
