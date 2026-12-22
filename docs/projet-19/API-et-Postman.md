# Projet n° 19 — Gestion de location de voitures
**DARIF Lahoucine · SITCN 2 · ENSA Agadir**

[Code source et procédure de lancement](https://github.com/lahoucinedarif/location-voitures/tree/b56b1008b9cf4435180f3d4e89ca15a37b336b86) · Version `b56b100`

## Démarche de développement

Le premier commit (`e82518b`) regroupe le projet Maven, le module commun, Eureka, la passerelle et les scripts PostgreSQL. La version `b56b100` intègre les six services métier et l’interface React. Les contrôleurs exposent les opérations HTTP et les dépôts JPA assurent la persistance par domaine. Les tests JUnit contrôlent l’authentification et la passerelle. Les collections Postman permettent de suivre les échanges depuis l’inscription jusqu’au paiement du contrat.

## Référence des API REST

Les chemins du tableau incluent le préfixe `/api`. Utiliser `http://127.0.0.1:8082` en local, le port 18082 pour la démonstration isolée ou le port 8080 avec Eureka. Les requêtes avec corps utilisent JSON. Les dates suivent le format `AAAA-MM-JJ` et les montants sont en MAD.

Les appels protégés utilisent `Authorization: Bearer {{token}}` dans la collection manuelle. Le personnel regroupe les rôles AGENT et ADMIN. Un client accède uniquement à ses propres réservations. Les routes réservées aux échanges internes entre services ne passent pas par la passerelle.

### Passerelle et session

Ces trois opérations exigent l’en-tête `X-Ait-Brayim-Session: 1`. Le navigateur utilise le cookie `ait_brayim_session`.

| Méthode et chemin | Accès | Description |
|---|---|---|
| `POST /api/session` | Jeton valide | Créer le cookie de session et retourner son échéance. |
| `GET /api/session` | Session navigateur | Lire l’échéance. Retourner 204 en l’absence de cookie. |
| `DELETE /api/session` | Navigateur | Effacer le cookie (204). |

### Authentification et utilisateurs

| Méthode et chemin | Accès | Description |
|---|---|---|
| `POST /api/auth/register` | Public | Créer un compte CLIENT avec name, email et password. Retourner un jeton (201). |
| `POST /api/auth/login` | Public | Vérifier email et password et délivrer un jeton. |
| `GET /api/auth/me` | Connecté | Lire le profil et le rôle du compte courant. |
| `PUT /api/auth/password` | Connecté | Remplacer le mot de passe avec current et password. Une nouvelle connexion est nécessaire (204). |
| `GET /api/users` | ADMIN | Lister les comptes. |
| `GET /api/users/{id}` | ADMIN | Consulter un compte par son identifiant. |
| `GET /api/users/customers` | Personnel | Lister les comptes clients actifs pour le rattachement des dossiers. |
| `POST /api/users` | ADMIN | Créer un compte avec les champs account et role (201). |
| `PUT /api/users/{id}` | ADMIN | Modifier le rôle, l’état et éventuellement le mot de passe. |
| `DELETE /api/users/{id}` | ADMIN | Désactiver un compte (204). |

### Dossiers clients

| Méthode et chemin | Accès | Description |
|---|---|---|
| `GET /api/clients` | Personnel | Consulter les dossiers de l’agence. |
| `GET /api/clients/me` | Connecté | Retrouver le dossier du compte courant, s’il existe. |
| `POST /api/clients/me` | CLIENT | Soumettre son dossier pour vérification (201). L’agence décide de son activation. |
| `POST /api/clients` | Personnel | Créer un dossier rattaché au compte indiqué par accountId (201). |
| `PUT /api/clients/{id}` | Personnel | Vérifier ou modifier le dossier et définir son état actif. |

### Véhicules et catégories

| Méthode et chemin | Accès | Description |
|---|---|---|
| `GET /api/vehicles/catalog` | Public | Lister les modèles et les tarifs sans les immatriculations. |
| `GET /api/vehicles` | Personnel | Consulter le parc interne et les relevés des véhicules. |
| `POST /api/vehicles` | ADMIN | Enregistrer un véhicule avec sa catégorie, ses caractéristiques et son tarif. |
| `PUT /api/vehicles/{id}` | ADMIN | Actualiser une fiche hors location, sans réduire le kilométrage. |
| `GET /api/categories` | Public | Lister les catégories. |
| `POST /api/categories` | ADMIN | Créer une catégorie avec label et description. |
| `PUT /api/categories/{id}` | ADMIN | Modifier une catégorie. |
| `DELETE /api/categories/{id}` | ADMIN | Supprimer une catégorie. |

### Disponibilités et réservations

| Méthode et chemin | Accès | Description |
|---|---|---|
| `GET /api/availability` | Connecté | Fournir les paramètres startDate et endDate pour obtenir les identifiants disponibles. |
| `GET /api/reservations` | Connecté | Lister les réservations visibles pour le compte. |
| `GET /api/reservations/{id}` | Connecté | Consulter une réservation autorisée. |
| `POST /api/reservations` | Connecté | Envoyer vehicleId, startDate et endDate. Le personnel précise aussi le numéro du dossier clientId (201). |
| `PUT /api/reservations/{id}` | Personnel | Modifier une réservation confirmée avant son départ. |
| `DELETE /api/reservations/{id}` | Connecté | Annuler une réservation accessible avant le départ. |

### Contrats et retours

| Méthode et chemin | Accès | Description |
|---|---|---|
| `GET /api/contracts` | Personnel | Consulter les contrats de l’agence. |
| `POST /api/contracts` | Personnel | Ouvrir le contrat avec reservationId, km, fuel et deposit. Le second conducteur extraClientId est facultatif (201). |
| `POST /api/contracts/{id}/return` | Personnel | Enregistrer km, fuel, damageFee, fuelFee et conditionNote au retour. |

### Paiements

| Méthode et chemin | Accès | Description |
|---|---|---|
| `GET /api/payments` | Personnel | Consulter les encaissements. |
| `GET /api/payments/contract/{id}/balance` | Personnel | Lire le total, les versements et le reste dû après retour. Utiliser l’identifiant du contrat. |
| `POST /api/payments` | Personnel | Enregistrer contractId, requestId, method et amount (201). Réutiliser requestId uniquement pour répéter le même paiement. |

## Échanges REST entre microservices

Les dix opérations suivantes utilisent les adresses internes des services. Le scénario Full les sollicite indirectement au cours de la location. Par exemple, le service de paiement consulte le contrat pour calculer le solde et signale son règlement au service de location.

| Service | Méthode et chemin interne | Responsabilité |
|---|---|---|
| auth-service | `GET /internal/customers/{id}` | Vérifier que le compte appartient à un client actif et lire son profil. |
| client-service | `GET /internal/clients/{id}` | Retrouver un dossier par son numéro. |
| client-service | `GET /internal/accounts/{id}` | Retrouver le dossier associé au compte connecté. |
| vehicle-service | `GET /internal/vehicles` | Fournir le parc pour la recherche de disponibilités. |
| vehicle-service | `GET /internal/vehicles/{id}` | Lire l’état et les caractéristiques d’un véhicule. |
| vehicle-service | `POST /internal/vehicles/{id}` | Affecter le véhicule au contrat ou le libérer et actualiser le kilométrage au retour. |
| reservation-service | `GET /internal/reservations/{id}` | Consulter la réservation avant d’ouvrir un contrat. |
| reservation-service | `POST /internal/reservations/{id}` | Mettre à jour la réservation en fonction de l’opération sur le contrat. |
| rental-service | `GET /internal/contracts/{id}` | Fournir le contrat et son montant au service de paiement. |
| rental-service | `POST /internal/contracts/{id}/paid` | Marquer un contrat clôturé comme payé lorsque le solde est nul. |

## Exécuter les collections Postman

Depuis la racine du projet, compiler les services avec `mvn package`. Les instructions de démarrage et les prérequis figurent dans le README du dépôt.

1. **Quick, 13 requêtes**. Lancer l’application avec `.\scripts\start-local.bat` puis importer le fichier Quick. Choisir **Run collection**, une itération, dans l’ordre initial. Aucun compte requis.
2. **Full, 45 requêtes**. Pour tester un parcours complet sur des données H2 temporaires, lancer la commande ci-dessous. Attendre le message de disponibilité de l’API. Renseigner dans les valeurs locales de Postman `demoAdminEmail` et `demoAdminPassword` à partir des deux lignes de `target/postman-demo/admin.txt` généré sur le poste. Garder les cookies activés. Exécuter la collection entière dans l’ordre, en une itération. Le statut entre crochets de chaque requête indique le résultat attendu, y compris les refus.
3. **Manuelle, 19 requêtes**. Dans le fichier sans suffixe Quick ou Full, choisir chaque opération selon le rôle connecté et reporter les identifiants des réponses dans les variables de la collection. L’inscription et la connexion renseignent `token`.

### Démarrer la démonstration isolée

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/backend.ps1 -Postman
```

### Arrêter la démonstration isolée

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/backend.ps1 -Postman -Stop
```

