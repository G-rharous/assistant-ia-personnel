# Assistant IA personnel

Assistant IA personnel gratuit Android + Web avec commandes vocales, automatisation locale et connecteurs GitHub, Cloudflare et Google Drive.

## Structure et technologies

Le dépôt initial ne contenait que ce README (aucun code ni dépendance applicative). Il évolue vers :

- `android/` : APK Android Kotlin avec accueil, assistant vocal natif et interface Web embarquée.
- `web/` : interface HTML/CSS/JavaScript sans framework ni dépendance externe.
- `.github/workflows/android.yml` : compilation Android et publication de l'APK debug comme artefact GitHub Actions.

## Application Android

Ouvrir `android/` dans Android Studio, ou compiler et tester en local avec JDK 17 et Android SDK 35 :

```sh
cd android
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

L'APK sera créé dans `android/app/build/outputs/apk/debug/app-debug.apk`. Il inclut les fichiers `web/` comme ressources locales et propose au démarrage l'interface de discussion et l'assistant vocal natif. L'APK du workflow GitHub Actions est un APK debug : télécharger `assistant-ia-personnel-debug-apk` depuis une exécution réussie et ouvrir l'APK sur le téléphone. À la première utilisation, autoriser le microphone si nécessaire. La reconnaissance vocale privilégie le service sur appareil et peut dépendre de sa disponibilité/réseau. La phrase reconnue dans l'assistant vocal natif va au fournisseur IA choisi, puis seule une réponse JSON strictement validée peut ouvrir WhatsApp, Chrome, YouTube ou les paramètres, lancer une recherche Web, ou demander au système une alarme/un minuteur. Les actions ou champs inconnus sont refusés.

Dans l'interface Web embarquée, le bouton **Menu** donne accès aux discussions récentes et aux paramètres, y compris sur petit écran. La dictée y passe par la reconnaissance native en `fr-FR`; elle privilégie le mode sur appareil et ne passe au service vocal système que si vous l'avez explicitement autorisé dans les paramètres de l'assistant vocal.

**Fournisseur Android par défaut :** Ollama à `http://localhost:11434/v1`, modèle `llama3.2`. Il faut installer Ollama et le modèle localement; rien n'est embarqué dans l'APK. Dans un émulateur Android, l'hôte est généralement accessible via `http://10.0.2.2:11434/v1`. L'autre choix, **API compatible configurée par moi**, n'envoie rien tant que vous n'avez pas sélectionné ce fournisseur et enregistré son adresse. Une API en ligne doit utiliser HTTPS; sa clé est facultative et aucune clé n'est codée en dur. Vérifiez que le service choisi est gratuit pour respecter le budget. Les réglages, dont la clé, restent dans les préférences privées de l'application Android (non chiffrées); évitez les appareils partagés. Le trafic HTTP est autorisé pour prendre en charge Ollama local : n'utilisez que des adresses de confiance. Les recherches Web n'ont lieu que si l'action `rechercher` est validée et ouvrent une recherche Google dans le navigateur.

La reconnaissance vocale privilégie le service Android **sur appareil** lorsqu'il est disponible. Sinon, le service vocal système reste désactivé jusqu'à ce que l'option correspondante soit cochée dans Paramètres IA; ce service peut envoyer l'audio via le réseau selon sa configuration.

## Interface Web

Ouvrir `web/index.html` dans un navigateur moderne, ou servir le dossier avec un serveur statique. Le microphone repose sur l'API Web Speech (principalement prise en charge par Chromium) et peut nécessiter un contexte sécurisé (`https://` ou `localhost`).

Dans **Menu → Paramètres**, configurer une URL d'API compatible avec le format OpenAI Chat Completions, un modèle, et facultativement une clé. Aucun fournisseur payant n'est imposé. Pour Ollama sur le même téléphone, utiliser `http://127.0.0.1:11434/v1/chat/completions` et le nom du modèle installé. L'interface Android native appelle Ollama sans navigateur; pour l'interface Web embarquée, Ollama doit aussi autoriser l'origine `http://assistant.local` dans sa configuration CORS, par exemple via `OLLAMA_ORIGINS=http://assistant.local` avant de lancer `ollama serve`. L'interface ne fournit pas de serveur IA et n'envoie pas de requête sans configuration. L'historique, les paramètres et la clé sont stockés uniquement dans le stockage local de l'application/navigateur; ne saisissez pas une clé sensible sur un appareil partagé.

## Connecteurs (préparation manuelle seulement)

Aucun compte n'est connecté, aucune clé n'est incluse et aucun service n'est déployé. Les fonctions de connecteur et l'authentification OAuth ne sont pas encore implémentées : les éléments ci-dessous sont les étapes préparatoires, pas des intégrations actives.

### GitHub

1. Créer un dépôt et pousser une branche; choisir la visibilité souhaitée.
2. Dans **Settings → Actions → General**, activer les workflows nécessaires et limiter les permissions par défaut.
3. Le workflow Android de ce dépôt s'exécute sur les pushes et pull requests vers `main` ainsi que manuellement; récupérer `assistant-ia-personnel-debug-apk` depuis l'onglet Actions.
4. Pour publier `web/` sur GitHub Pages, activer d'abord Pages dans **Settings → Pages** et choisir **GitHub Actions** comme source de build et déploiement. Le jeton du workflow ne peut pas activer Pages pour le dépôt. Le workflow Android peut ensuite publier le site si l'exécution manuelle est lancée avec `deploy_web=true`; le workflow Pages séparé ne déploie qu'avec un commit commençant par `deploy-pages:`. Le site publié est public; le dépôt reste privé. GitHub Pages sur un dépôt privé nécessite un forfait GitHub Pro/Team/Enterprise. Si le compte n'y a pas déjà accès, le workflow échouera sans modifier la visibilité du dépôt; ne souscrivez pas à un forfait payant pour ce projet.
5. Pour une future intégration API, créer une GitHub App avec les seules permissions requises, puis stocker ses secrets dans **Settings → Secrets and variables → Actions**. Ne jamais placer un jeton dans le code ou le navigateur.

### Cloudflare

1. Créer un compte Cloudflare gratuit et ajouter le dépôt via **Workers & Pages → Create → Pages → Connect to Git**.
2. Choisir `web` comme répertoire racine, sans commande de build, et publier uniquement après approbation explicite.
3. Le déploiement n'est pas configuré ni lancé par ce projet. Si des secrets deviennent nécessaires, les ajouter comme variables chiffrées dans les paramètres du projet Cloudflare; ne pas les committer.
4. Le forfait gratuit est soumis aux conditions et limites Cloudflare en vigueur; vérifier celles-ci avant usage.

### Google Drive

1. Créer un projet dans Google Cloud Console et activer l'API Google Drive.
2. Configurer l'écran de consentement OAuth et renseigner les utilisateurs de test.
3. Créer un identifiant OAuth adapté au client envisagé (application Web ou Android), en limitant les origines/redirect URI autorisées.
4. Pour un futur accès en lecture seule, demander le scope minimal `drive.file` plutôt qu'un accès global. Ne pas partager les identifiants client secrets dans le code frontal.
5. Ce dépôt n'implémente pas OAuth ni les opérations Drive; aucune connexion n'a été effectuée.

## Gratuité et limites

Le code, les builds GitHub Actions sous quotas gratuits et un modèle exécuté localement peuvent coûter 0 FCFA. L'hébergement, la reconnaissance vocale, les services cloud et les quotas dépendent des appareils et offres utilisés; « gratuit » n'est pas garanti pour tout service tiers. Aucune ressource payante ou aucun déploiement n'est activé par ce dépôt.
