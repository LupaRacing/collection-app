# Collection — appli Android partagée (pièces de 2 € et livres)

## 1. Créer le projet Firebase (une seule fois, ~5 min)

1. Aller sur https://console.firebase.google.com et se connecter avec un compte Google.
2. **Créer un projet** → nom au choix (ex. `collection-pieces`) → Google Analytics : **désactivé** → Créer.
3. **Ajouter une appli Android** (icône Android sur la page d'accueil du projet) :
   - Nom du package : `com.collection.app` (exactement)
   - Le reste : laisser vide → **Enregistrer l'application**
   - **Télécharger `google-services.json`** et le copier dans `CollectionApp/app/`
   - Ignorer les étapes suivantes (« Ajouter le SDK »…) : c'est déjà fait dans le code.
4. **Authentication** (menu Créer → Authentication) → Commencer → onglet *Méthode de connexion* → **Anonyme** → Activer → Enregistrer.
5. **Firestore Database** (menu Créer → Firestore Database) → Créer une base de données :
   - Emplacement : `eur3 (europe-west)` ou `europe-west9 (Paris)`
   - Démarrer en **mode production**
   - Onglet **Règles** → remplacer tout par le contenu du fichier `firestore.rules` → **Publier**.

C'est gratuit (formule Spark) : pour 10 personnes on reste très loin des limites.

## 2. Compiler l'APK

```
gradlew assembleRelease
```
L'APK est dans `app/build/outputs/apk/release/app-release.apk`.

La release est signée avec `%USERPROFILE%\.collection\collection.keystore` (copie de la clé de
debug d'origine). **La sauvegarder hors de ce PC** : sans elle, plus aucune mise à jour ne
s'installe sur les téléphones (il faudrait désinstaller l'appli partout).

## Publier une mise à jour

1. Dans `app/build.gradle.kts` : `versionCode` +1 et nouveau `versionName`.
2. `.\tools\release.ps1 "Ce qui change"` : compile et publie l'APK sur
   https://github.com/LupaRacing/collection-app-releases (dépôt **public**).

À l'ouverture, l'appli voit la nouvelle version et propose « Mettre à jour » → téléchargement
→ « Installer ». Les données ne sont pas touchées.

## 3. Installer et démarrer

- Envoyer l'APK sur chaque téléphone (WhatsApp, mail, câble…) et l'ouvrir.
  Android demande d'autoriser « l'installation d'applis inconnues » pour cette source : accepter.
- **Une seule personne** crée la collection (elle démarre avec ce qui était coché dans l'Excel),
  puis partage le code à 6 caractères depuis l'icône « Le groupe ».
- Les autres choisissent **Rejoindre** et entrent ce code.

## Mettre à jour le catalogue

Si le fichier Excel évolue (nouvelles pièces commémoratives, nouveaux livres) :
```
python -I tools/extract_xlsx.py "chemin/vers/fichier.xlsx" app/src/main/assets
```
puis publier une mise à jour (voir plus haut). Les nouvelles années des pièces courantes
s'ajoutent automatiquement chaque 1er janvier, sans mise à jour.
