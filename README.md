# ait-brayim-location — Location de voitures à Agadir

Interface française React / Vite, passerelle Spring Cloud, six services Spring Boot et un registre Eureka pour le profil PostgreSQL. Les montants sont en MAD TTC.

## Lancement sous Windows

Prérequis : Java 21 ou supérieur, Maven 3.9 (ou Maven intégré à IntelliJ), Node.js 24 et npm. Depuis la racine du dépôt, fermer les anciens serveurs Vite et Java du projet. Dans IntelliJ, utiliser **Deactivate** sur les connexions H2 ouvertes. Le moteur H2 embarqué nécessite un accès exclusif à ses fichiers.

    .\scripts\start-local.bat

Le script compile le projet, démarre les services Java en arrière-plan, attend leur démarrage puis lance Vite sur http://localhost:5173. Les journaux et les bases se trouvent dans le dossier ignoré `.local-data`. Le premier lancement sauvegarde une éventuelle base de comptes existante sous `accounts-before-roles.bak`. Le profil local crée six véhicules d’exemple lorsque le parc et les catégories sont vides.

Pour lire les identifiants initiaux de l’administrateur sur votre poste :

    Get-Content .local-data\admin.txt

La première ligne est l’adresse e-mail, la seconde le mot de passe aléatoire. Ce fichier est confidentiel. Changer le mot de passe depuis **Mon profil**. Le fichier conserve la valeur initiale, qui ne fonctionne plus après le changement. Le lancement ne réinitialise jamais un compte existant. Les comptes créés avant l’ajout des rôles sont des clients.

Après connexion ou inscription, le navigateur échange le jeton auprès de la passerelle via `POST /api/session`. Le cookie `ait_brayim_session` est limité à `/api` avec HttpOnly et SameSite=Strict. Secure est activé par défaut et désactivé pour le profil local HTTP. L’interface envoie `X-Ait-Brayim-Session: 1` pour les requêtes avec cookie. Au rechargement, elle consulte `GET /api/session` et `GET /api/auth/me` sans prolonger les 30 minutes de validité. La déconnexion supprime le cookie par `DELETE /api/session`. Un redémarrage du service auth nécessite une reconnexion. Les clients API peuvent toujours utiliser le jeton Bearer directement.

Pour arrêter Vite, utiliser Ctrl+C. Pour arrêter les processus Java locaux lancés par le script :

    .\scripts\stop-local.bat

Pour relancer uniquement le backend déjà compilé, utiliser `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/backend.ps1`. Dans un terminal séparé, démarrer Vite avec `$env:API_PROXY='http://127.0.0.1:8082'` puis `npm.cmd --prefix frontend run dev`.

## Démonstration

1. L’administrateur ouvre **Agence → Utilisateurs → + Utilisateur**, choisit Agent et renseigne ses identifiants. Il peut modifier le rôle, réinitialiser le mot de passe ou désactiver le compte. Les anciens jetons sont alors refusés.
2. Un visiteur parcourt le catalogue, choisit ses dates et crée son compte. L’inscription publique crée toujours un client. Utiliser exclusivement des données fictives pour les essais.
3. Depuis le profil client, compléter le dossier. L’agent ouvre **Clients → Vérifier**, contrôle les justificatifs, choisit **Actif** et enregistre. L’agent peut aussi créer un compte puis un dossier au comptoir.
4. Le client actualise son dossier, recherche les disponibilités et confirme une réservation. Une location exige un âge minimum de 21 ans et des documents valides jusqu’au retour. La date de retour est exclue du calendrier réservé.
5. Pour une démonstration immédiate, choisir un départ aujourd’hui et un retour demain. Dans **Réservations**, l’agent clique sur **Départ**, renseigne le kilométrage et la caution, puis valide. Un départ est possible pendant la période réservée. Un contrat imprimable est disponible dans **Contrats**.
6. L’agent enregistre le retour. Chaque jour de retard coûte 1,5 fois le tarif journalier, auxquels s’ajoutent les frais saisis. La caution reste distincte du règlement. Dans **Paiements**, enregistrer les versements déjà reçus et imprimer le reçu. Aucun débit bancaire externe n’est effectué.
7. L’administrateur gère catégories, tarifs et véhicules dans **Parc auto**. Le tableau de bord indique les recettes enregistrées et le taux d’occupation instantané. Utiliser **Actualiser** après une opération dans une autre session.

## Ports et bases

| Composant | Local H2 | PostgreSQL / Eureka | Base PostgreSQL |
|---|---:|---:|---|
| Frontend | 5173 | 5173 | |
| API Gateway | 8082 | 8080 | |
| Auth | 8081 | 8081 | auth_db |
| Client | 8092 | 8082 | client_db |
| Vehicle | 8093 | 8083 | vehicle_db |
| Reservation | 8094 | 8084 | reservation_db |
| Rental | 8095 | 8085 | rental_db |
| Payment | 8096 | 8086 | payment_db |
| Discovery Server | désactivé | 8761 | |

## Mode PostgreSQL

Sur une installation neuve, exécuter `psql -U postgres -f database/init.sql` dans un terminal. Saisir les six mots de passe demandés et utiliser les mêmes valeurs pour les variables de connexion des services. Si des bases existent déjà, ne créer que les rôles et bases manquants. Le service de réservation nécessite l’extension PostgreSQL `btree_gist`. L’installer dans reservation_db si son compte ne peut pas la créer.

Sur chaque service métier, définir un secret partagé aléatoire `INTERNAL_SECRET` d’au moins 32 caractères et le mot de passe de sa base dans `AUTH_DB_PASSWORD`, `CLIENT_DB_PASSWORD`, `VEHICLE_DB_PASSWORD`, `RESERVATION_DB_PASSWORD`, `RENTAL_DB_PASSWORD` ou `PAYMENT_DB_PASSWORD`. Les suffixes `_DB_URL` et `_DB_USER` permettent de personnaliser les accès. Dans auth-service, définir aussi `ADMIN_EMAIL` et `ADMIN_PASSWORD` (12 caractères minimum) pour créer le premier administrateur.

Exécuter `mvn install`, puis lancer discovery-server, auth-service, les cinq autres services et api-gateway avec `mvn -pl NOM_MODULE spring-boot:run` dans des terminaux séparés. La passerelle découvre les services via Eureka. Les appels REST internes utilisent les ports du tableau par défaut et acceptent des URL explicites via AUTH_URL, CLIENT_URL, VEHICLE_URL, RESERVATION_URL et RENTAL_URL. Pour Vite, définir `$env:API_PROXY='http://localhost:8080'` avant `npm.cmd --prefix frontend run dev`. Les deux profils utilisent des bases distinctes et ne doivent pas être lancés ensemble.

## Vérifications

- `mvn test` et `npm.cmd --prefix frontend run build`.
- Après compilation des JAR et arrêt des services locaux, exécuter les lignes suivantes pour tester les rôles et le parcours complet sur des bases H2 temporaires. Attendre la disponibilité de l’API avant le test. Un redémarrage en mode test réinitialise les données de démonstration.

      powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/backend.ps1 -TestData
      node scripts/test-local.mjs
      powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/backend.ps1 -TestData -Stop


## Limites de déploiement

Démonstration sur un poste, une instance par service. Les opérations de caisse sont sérialisées par instance. L’application utilise la mise à jour automatique du schéma Hibernate. Avant exposition publique, prévoir migrations versionnées, TLS sur le réseau privé, stockage des secrets et clés persistantes, sauvegardes et gestion de la conservation des données. Les règlements sont enregistrés manuellement et les impressions PDF passent par le navigateur.
