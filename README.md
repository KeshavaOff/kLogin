# kLogin
Plugin de connexion pour Paper 26.3 (Java 25). Créé par **Keshava**.

## Commandes
| Commande | Effet |
|---|---|
| `/register <mdp> <mdp>` | Créer son compte |
| `/login <mdp>` (`/l`) | Se connecter |
| `/changepassword <ancien> <nouveau>` (`/changemdp`) | Changer de mot de passe |
| `/resetlogin <pseudo>` | Supprimer un compte (`klogin.admin`) |
| `/klogin reload` | Recharger la configuration (`klogin.admin`) |

## Installation
1. Onglet **Actions** : ouvrir la dernière compilation réussie et télécharger **kLogin**.
2. Mettre le `.jar` dans `plugins/` et redémarrer.
3. Dans `spigot.yml`, mettre `commands: log: false` pour ne pas écrire les mots de passe en console.

## Configuration
- `config.yml` : langue, menus, écran noir, cooldowns, mises à jour (`maj.depot`).
- `lang/fr.yml`, `lang/en.yml` : tous les textes.
