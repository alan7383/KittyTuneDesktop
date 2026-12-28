# KittyTune face à l'app SoundCloud

> Page écrite par `scripts/soundcloud-parity.py` : modifiez `scripts/soundcloud-parity.json`, pas ce fichier.
> Référence : SoundCloud Android 2026.12.04-beta. Serveur interrogé le 2026-12-28.
>
> ✅ le code est là · ⬜ à faire · – sans objet sur cette app

**34 faites · 15 à faire · 3 en attente de SoundCloud**

## À faire, dans l'ordre conseillé

| Fonction | Desktop | Android | |
|---|:-:|:-:|---|
| **Titres réservés aux abonnés : « suivre pour écouter »** | ⬜ | ⬜ | L'upload les gère déjà, pas l'écoute. |
| **Ne plus apparaître dans les top fans** | ⬜ | ⬜ | Réglage de confidentialité. Le côté artiste est fait. |
| **Retirer les likes importés** | ⬜ | ⬜ | D'un coup, après un import raté par exemple. |
| **Vrais amis** | ⬜ | ⬜ | Les gens que vous suivez et qui vous suivent. |
| **Badge « HD » pendant la lecture** | ⬜ | ⬜ | Quand le flux est en AAC 256 kbps. |
| **Sorties à venir avec compte à rebours** | ⬜ | ⬜ | Elles sont écartées pour le moment. |
| **Secours hors ligne** | ⬜ | ⬜ | Proposer les titres encore en cache quand le réseau tombe. |
| **Choisir ses titres du Spotlight** | ⬜ | ⬜ | Compte payant : ne pourra pas être essayé avec un compte gratuit. |
| **Partage en vidéo** | ⬜ | ⬜ | Extrait audio et pochette, pour les stories. |
| **Widget « Vos likes »** | – | ⬜ |  |
| **Raccourcis sur l'icône de l'app** | – | ⬜ | Recherche, lire les likes. |
| **Chromecast** | ⬜ | ⬜ | Gros chantier. |
| **Tendances dans la recherche** | ⬜ | ⬜ | Encore éteint chez SoundCloud. |
| **Copier une playlist** | ⬜ | ⬜ |  |
| **Signaler une musique manquante** | ⬜ | ⬜ | Depuis le menu d'un profil. |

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
| **Stations aimées** | ✅ | ✅ | Aimées depuis leur page, relues depuis SoundCloud, avec leur filtre dans la bibliothèque. |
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
