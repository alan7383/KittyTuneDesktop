# KittyTune face à l'app SoundCloud

> Page écrite par `scripts/soundcloud-parity.py` : modifiez `scripts/soundcloud-parity.json`, pas ce fichier.
> Référence : SoundCloud Android 2026.12.04-beta. Serveur interrogé le 2026-12-28.
>
> ✅ le code est là · ⬜ à faire · – sans objet sur cette app

**47 faites · 12 à faire · 3 en attente de SoundCloud**

## À faire, dans l'ordre conseillé

| Fonction | Desktop | Android | |
|---|:-:|:-:|---|
| **Titres réservés aux abonnés : « suivre pour écouter »** | ⬜ | ⬜ | L'upload les gère déjà, pas l'écoute. |
| **Badge « HD » pendant la lecture** | ⬜ | ⬜ | Quand le flux est en AAC 256 kbps. |
| **Secours hors ligne** | ⬜ | ⬜ | Proposer les titres encore en cache quand le réseau tombe. |
| **Partage en vidéo** | ⬜ | ⬜ | Extrait audio et pochette, pour les stories. |
| **Widget « Vos likes »** | – | ⬜ |  |
| **Raccourcis sur l'icône de l'app** | – | ⬜ | Recherche, lire les likes. |
| **Chromecast** | ⬜ | ⬜ | Gros chantier. |
| **Tendances dans la recherche** | ⬜ | ⬜ | Encore éteint chez SoundCloud. |
| **Copier une playlist** | ⬜ | ⬜ |  |
| **Partager une capture d'écran avec le lien du titre** | – | ⬜ | L'app le propose juste après une capture. |
| **Tri de la bibliothèque (titre, artiste, mise à jour)** | ⬜ | ⬜ | Le tri par titre et par artiste existe dans le code mais aucun menu ne le propose ; « mis à jour récemment » n'existe pas. |
| **Filtres de la page Téléchargements** | ⬜ | ⬜ | Tout, titres, playlists, albums, stations. |

## En attente de SoundCloud

Leur app a le code, mais leur serveur ne connaît pas encore la requête.

| Fonction | Desktop | Android | |
|---|:-:|:-:|---|
| **Concerts près de chez vous** | ⬜ | ⬜ | Peut-être réservé aux abonnés payants. |
| **Commentaires populaires** | ✅ | ✅ | Codé : le tri apparaîtra tout seul le jour venu. |
| **Auditeurs réguliers et écoutes recommandées par titre** | ⬜ | ⬜ |  |

## Fait

| Fonction | Desktop | Android | |
|---|:-:|:-:|---|
| **Filtres d'ambiance des likes** | ✅ | ✅ | Panneau fermé par défaut, ouvert par un bouton à côté du tri. |
| **Lien d'achat visible par l'auditeur** | ✅ | ✅ | Pastille « Soutenir » discrète : lien, vitrine, achat du titre et de ses fichiers, dons. Marque sur les titres en vente, section sur les profils, recommandations dans Mes achats. |
| **Ne plus apparaître dans les top fans** | ✅ | ✅ | Page « Compte et confidentialité SoundCloud » des réglages. |
| **Montrer les premiers et top fans sur ses titres** | ✅ | ✅ | Aussi dans l'Artist Studio. |
| **Montrer son activité dans les découvertes** | ✅ | ✅ | « Aimé par » et playlists sociales. |
| **Notifications par e-mail et sur le téléphone** | ✅ | ✅ | Dans la page Notifications. |
| **Adresses e-mail du compte** | ✅ | ✅ | Avec renvoi de l'e-mail de confirmation. |
| **Supprimer son compte** | ✅ | ✅ | Demande de taper son nom. Jamais essayé en vrai. |
| **Retirer les likes importés** | ✅ | ✅ | Aussi : les remplacer par une playlist. Visible quand un service est connecté. |
| **Voir son abonnement** | ✅ | ✅ | Formule en cours et minutes d'upload. |
| **Vrais amis** | ✅ | ✅ | Dans vos abonnements, et « Suivi par… » sur le profil des autres. |
| **Sorties à venir avec compte à rebours** | ✅ | ✅ | En haut du profil et dans la page de l'album. SoundCloud n'envoie aucune sortie annoncée pour l'instant (28 décembre 2026, 180 artistes connus vérifiés) : pas encore vu en vrai. |
| **Choisir ses titres du Spotlight** | ✅ | ✅ | Compte payant : verrouillé sur un compte gratuit, enregistrement jamais essayé en vrai. |
| **Stations aimées** | ✅ | ✅ | Aimées depuis leur page, relues depuis SoundCloud, avec leur filtre dans la bibliothèque. |
| **Filtre « téléchargées » (playlists, albums, stations)** | ✅ | ✅ | Dans la bibliothèque. Sans filtre de type, tout ce qui est téléchargé est listé, dossiers compris. |
| **Signaler une musique manquante** | ✅ | ✅ | Depuis le menu d'un profil : ouvre le formulaire de SoundCloud, artiste et pays déjà remplis. |
| **Bloquer et débloquer depuis un profil** | ✅ | ✅ |  |
| **Page d'un profil bloqué** | ✅ | ✅ |  |
| **Bloquer, débloquer et signaler depuis une conversation** | ✅ | ✅ |  |
| **Champ de message remplacé quand la personne est bloquée** | ✅ | ✅ |  |
| **Premier message d'un inconnu : bloquer ou signaler** | ✅ | ✅ |  |
| **Bloquer et signaler depuis un commentaire** | ✅ | ✅ |  |
| **Signaler un profil** | ✅ | ✅ |  |
| **Signaler un titre** | ✅ | ✅ | Masqué par défaut dans le menu des titres, à réactiver dans les réglages. |
| **Bouton Suivre remplacé par « Bloqué »** | ✅ | ✅ |  |
| **Notifications des personnes bloquées masquées** | ✅ | ✅ |  |
| **Dire pourquoi un abonnement est refusé** | ✅ | ✅ | La personne vous a bloqué, ou limite d'âge. |
| **Liste des comptes bloqués** | ✅ | ✅ | En plus de l'app officielle. |
| **Artist Studio** | ✅ | ✅ |  |
| **Upload et modification de titres** | ✅ | ✅ |  |
| **Amplify** | ✅ | ✅ |  |
| **Top fans** | ✅ | ✅ |  |
| **Badges de titre** | ✅ | ✅ |  |
| **Spotlight des profils (lecture)** | ✅ | ✅ |  |
| **Soutien aux artistes** | ✅ | ✅ |  |
| **Réactions aux titres et commentaires** | ✅ | ✅ |  |
| **Notifications de sorties** | ✅ | ✅ |  |
| **Abonnés que vous connaissez** | ✅ | ✅ |  |
| **Aimé par les gens que vous suivez** | ✅ | ✅ |  |
| **Import des likes et playlists** | ✅ | ✅ |  |
| **Commentaires sur la forme d'onde** | ✅ | ✅ |  |
| **Accueil piloté par SoundCloud** | ✅ | ✅ |  |
| **Récap annuel** | ✅ | ✅ |  |
| **Messages et réglage de qui peut écrire** | ✅ | ✅ |  |
| **Vitesse de lecture** | ✅ | ✅ |  |
| **Android Auto** | – | ✅ |  |
| **Widgets du lecteur et de la recherche** | – | ✅ |  |

## Écarté exprès

- **Publicité et abonnements** : rien à offrir à vos utilisateurs.
- **Vente de titres et versements aux artistes** : paiements et fiscalité, trop lourd pour un client.
- **Stories d'artistes** : format pensé pour le téléphone, peu utilisé.
- **File d'attente partagée** : fait doublon avec Together.
- **Bandeau de protection des mineurs sur les profils** : éteint chez SoundCloud et réservé aux comptes protégés ; bloquer et signaler sont dans le menu du profil.
- **Date de naissance** : l'app ne la demande que pour vérifier l'âge, ce n'est pas un de ses réglages.
- **Données d'utilisation, actualités et publicités personnalisées** : ces trois réglages n'agissent que dans l'app et sur le site de SoundCloud ; rien dans KittyTune n'y est relié.
