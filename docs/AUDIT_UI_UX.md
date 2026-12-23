# Nocturne — Audit UI/UX & refonte visuelle

_Périmètre : application Android Nocturne (Jetpack Compose, Material 3), 4 onglets (Serveur, Stockage, Sécurité, Journaux) + chrome de l'application._
_Méthode : revue de code complète des écrans et composants partagés (aucun émulateur/appareil disponible pour des captures)._

## 5 forces

1. **Palette « ardoise douce » centralisée et lisible** : tokens dans `Theme.kt` (anthracite + accents pastel bleu pervenche, menthe, pêche, rose poudré), texte principal `#F1F2F5` sur `#16171B` (contraste > 15:1), surfaces textuelles secondaires conformes AA.
2. **Écran Stockage déjà refondu** : une entité = une carte, hiérarchie nom → méta → actions, boutons teintés, barre de sélection dédiée : c'est le modèle de référence pour le reste.
3. **Console serveur immédiatement compréhensible** : statut coloré + point pulsé, télémétrie à 3 tuiles, bouton Démarrer/Arrêter pleine largeur, pastille d'état persistante dans la barre supérieure.
4. **Sécurité par conception visible** : avertissement explicite avant FTP non chiffré, confirmations de suppression côté Stockage, checklist de configuration qui guide vers Stockage/Sécurité.
5. **Base technique saine** : edge-to-edge maîtrisé (insets barres système), Material 3 + icônes étendues, aucune dépendance externe, composants et thème mutualisés.

## 10 problèmes classés (Impact / Effort)

| # | Problème | Impact | Effort | Traitement |
|---|----------|--------|--------|------------|
| 1 | **Serveur — cartes Protocoles & Automatisation denses** : réglages hétérogènes empilés, séparés par de simples filets, faible scannabilité | Élevé | Moyen | Remplacées par des tuiles dédiées (une par protocole / réglage), sélecteur FTPS intégré à sa tuile |
| 2 | **Serveur — télémétrie illisible à 360 dp** : icône + « RÉCEPTION » ne tiennent pas dans ~70 dp, texte tronqué | Moyen | Faible | Icônes retirées, libellés courts, valeurs agrandies (`labelLarge` monospace) |
| 3 | **Serveur — statut peu explicite** : « Démarré » + sous-titre « En écoute sur l'IP » redondant avec la puce IP | Faible | Faible | Titres d'état explicites : En écoute / Démarrage… / Arrêt… / Erreur |
| 4 | **Serveur — accès rapide** : cible QR ~32 dp, commande copiable sans intitulé ni affordance claire | Moyen | Faible | Bouton QR 44 dp, encart « Commande de connexion » cliquable sur 2 lignes + icône copier |
| 5 | **Serveur — résumé des ports tronqué** sur une ligne, champs de formes 10 dp, chevron non animé | Faible | Faible | Résumé 3 lignes (ports + plage passive), chevron animé, champs 12 dp, libellés de section |
| 6 | **Journaux — liste dans un bloc unique encastré** avec filets, incohérente avec les cartes Stockage ; message en 12 sp | Moyen | Faible | Une carte par entrée, message 14 sp, badge de niveau teinté + horodatage |
| 7 | **Journaux — effacement de l'historique par simple icône, sans confirmation** (action irréversible) | Élevé | Faible | Bouton libellé « Effacer » + dialogue de confirmation (rose poudré) |
| 8 | **Journaux — titre d'écran dupliqué** avec le sous-titre de la barre supérieure | Faible | Faible | En-tête « Journal d'activité » + compteur filtré / total |
| 9 | **Sécurité — libellés ambigus ou boutons à risque de débordement** (« Auto-signé », « Importer .pub », « Débloquer les IP ») ; clés en simples lignes | Moyen | Faible | « Revenir au certificat auto-signé » pleine largeur, padding 10 dp sur les boutons jumelés, clés en cartes 14 dp |
| 10 | **Cibles tactiles < 44 dp** (refresh IP 32 dp, actions 38 dp) et `ProEmptyState` non centré | Moyen | Faible | Cibles 44–54 dp (refresh 44, clé 44, boutons 48–54), état vide centré |

## 5 recommandations concrètes (priorisées)

1. **Généraliser le vocabulaire « une entité = une carte »** : tuiles de réglage (`ProToggleTile`), cartes de liste, encarts encastrés — appliqué à Serveur, Sécurité et Journaux.
2. **Protéger chaque action destructive** par un bouton libellé et un dialogue de confirmation (Journal : fait ; Stockage : déjà en place).
3. **Tenir un plancher d'ergonomie** : cibles tactiles ≥ 44 dp, contenu ≥ 12 sp ; réserver `labelSmall` (11 sp monospace) aux eyebrows, badges et métadonnées.
4. **Poursuivre la chasse aux redondances** : titres barre supérieure / écran, sous-titres tronqués, textes d'aide envahissants.
5. **Valider sur appareil réel 360 dp** (captures des 4 onglets + TalkBack) — restant à faire faute d'émulateur.

## Fichiers modifiés

- `presentation/components/ProComponents.kt` : ajout de `ProToggleTile` (tuile de réglage réutilisable) et `proOutlinedButtonColors()` ; `ProEmptyState` centré.
- `presentation/screens/DashboardScreen.kt` : console en écoute, télémétrie lisible, checklist guidée, accès rapide retravaillé, protocoles et automatisation en tuiles, ports en accordéon animé.
- `presentation/screens/SecurityScreen.kt` : méthodes d'authentification en tuiles, clés SSH en cartes, actions TLS explicites, règle anti-force-brute mise en avant, boutons 48 dp.
- `presentation/screens/LogsScreen.kt` : en-tête compact, suppression confirmée, journal en cartes lisibles.
- `presentation/MainActivity.kt` : pastille d'état « En ligne » sans « · 0 » inutile.

_Aucune fonctionnalité, clé, route ou signature de callback n'a été modifiée._
