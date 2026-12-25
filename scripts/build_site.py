#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Emellane
# SPDX-License-Identifier: GPL-3.0-or-later
"""Build site/fr.html from the English site/index.html.

Every translation is an exact, counted replacement: if the English source changes
without a matching update here, the build fails loudly instead of silently drifting.
Run with --check to verify that site/fr.html is in sync (used by CI).
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SITE = ROOT / "site"
html = (SITE / "index.html").read_text(encoding="utf-8")


def rep(old: str, new: str, n: int = 1) -> None:
    global html
    c = html.count(old)
    if c != n:
        raise SystemExit(f"Expected {n} occurrence(s), found {c}: {old[:120]!r}")
    html = html.replace(old, new)


# ---------------------------------------------------------------- head
rep('<html lang="en">', '<html lang="fr">')
rep('<title>Nocturne — Android FTP / FTPS / SFTP server</title>',
    '<title>Nocturne — Serveur Android FTP / FTPS / SFTP</title>')
rep('<meta name="description" content="Nocturne turns your Android phone into a private local SFTP, explicit FTPS and FTP server. Dark Material 3 console, Storage Access Framework, no root required.">',
    '<meta name="description" content="Nocturne transforme votre téléphone Android en serveur local privé SFTP, FTPS explicite et FTP. Console Material 3 sombre, Storage Access Framework, aucun root requis.">')
rep('<meta property="og:title" content="Nocturne — Your phone, a private file server.">',
    '<meta property="og:title" content="Nocturne — Votre téléphone, un serveur de fichiers privé.">')
rep('<meta property="og:description" content="A dark, soft-slate console for SFTP, explicit FTPS and FTP on Android 14+, built with Kotlin and Jetpack Compose.">',
    '<meta property="og:description" content="Une console sombre aux teintes ardoise pour SFTP, FTPS explicite et FTP sur Android 14+, développée en Kotlin et Jetpack Compose.">')
rep('''  <meta property="og:locale" content="en_US">
  <meta property="og:locale:alternate" content="fr_FR">''',
    '''  <meta property="og:locale" content="fr_FR">
  <meta property="og:locale:alternate" content="en_US">''')
rep('<link rel="canonical" href="https://emellane.github.io/Nocturne/">',
    '<link rel="canonical" href="https://emellane.github.io/Nocturne/fr.html">')
rep('<meta property="og:url" content="https://emellane.github.io/Nocturne/">',
    '<meta property="og:url" content="https://emellane.github.io/Nocturne/fr.html">')
rep('<meta name="twitter:title" content="Nocturne — Your phone, a private file server.">',
    '<meta name="twitter:title" content="Nocturne — Votre téléphone, un serveur de fichiers privé.">')
rep('<meta name="twitter:description" content="A dark, soft-slate console for SFTP, explicit FTPS and FTP on Android 14+, built with Kotlin and Jetpack Compose.">',
    '<meta name="twitter:description" content="Une console sombre aux teintes ardoise pour SFTP, FTPS explicite et FTP sur Android 14+, développée en Kotlin et Jetpack Compose.">')
rep('content="Nocturne overview banner: three dark Android app screens — storage browser, server console and security settings — beside the headline “Your phone, a private file server.”"',
    'content="Bannière de présentation Nocturne : trois écrans sombres de l’application Android — navigateur de stockage, console serveur et paramètres de sécurité — à côté du titre « Votre téléphone, un serveur de fichiers privé. »"',
    n=2)

# ---------------------------------------------------------------- header / nav
rep('<a class="skip-link" href="#main">Skip to content</a>',
    '<a class="skip-link" href="#main">Aller au contenu</a>')
rep('<a class="brand" href="#top" aria-label="Nocturne — back to top">',
    '<a class="brand" href="#top" aria-label="Nocturne — retour en haut">', 2)
rep('''      <nav class="nav" id="primary-nav" aria-label="Primary">
        <a href="#features">Features</a>
        <a href="#screenshots">Screenshots</a>
        <a href="#security">Security</a>
        <a href="#stack">Stack</a>
        <a href="#faq">FAQ</a>
        <div class="nav-lang" role="group" aria-label="Language">
          <a href="index.html" lang="en" hreflang="en" aria-current="page">English</a>
          <a href="fr.html" lang="fr" hreflang="fr">Français</a>
        </div>
      </nav>''',
    '''      <nav class="nav" id="primary-nav" aria-label="Navigation principale">
        <a href="#features">Fonctionnalités</a>
        <a href="#screenshots">Captures d’écran</a>
        <a href="#security">Sécurité</a>
        <a href="#stack">Stack technique</a>
        <a href="#faq">FAQ</a>
        <div class="nav-lang" role="group" aria-label="Langue">
          <a href="index.html" lang="en" hreflang="en">English</a>
          <a href="fr.html" lang="fr" hreflang="fr" aria-current="page">Français</a>
        </div>
      </nav>''')
rep('''        <div class="lang-switch" role="group" aria-label="Language">
          <a href="index.html" lang="en" hreflang="en" aria-current="page">EN</a>
          <a href="fr.html" lang="fr" hreflang="fr">FR</a>
        </div>''',
    '''        <div class="lang-switch" role="group" aria-label="Langue">
          <a href="index.html" lang="en" hreflang="en">EN</a>
          <a href="fr.html" lang="fr" hreflang="fr" aria-current="page">FR</a>
        </div>''')
rep('''          <span>Download</span>
        </a>''', '''          <span>Télécharger</span>
        </a>''')
rep('aria-label="Open navigation"', 'aria-label="Ouvrir la navigation"')

# ---------------------------------------------------------------- hero
rep('<span class="pill pill-mint"><span class="dot"></span> v1.0.8 released · Android 14+</span>',
    '<span class="pill pill-mint"><span class="dot"></span> v1.0.8 disponible · Android 14+</span>')
rep('<p class="eyebrow">Android · FTP / FTPS / SFTP server</p>',
    '<p class="eyebrow">Android · serveur FTP / FTPS / SFTP</p>')
rep('<h1 id="hero-title">Your phone,<br><span class="grad">a private file server.</span></h1>',
    '<h1 id="hero-title">Votre téléphone,<br><span class="grad">un serveur de fichiers privé.</span></h1>')
rep('''            Nocturne turns your Android phone into a local <strong>SFTP</strong>, <strong>explicit FTPS</strong> and
            <strong>FTP</strong> server — wrapped in a dark, soft-slate Material 3 console. Built with Kotlin and
            Jetpack Compose on the Storage Access Framework. <strong>No root required.</strong>''',
    '''            Nocturne transforme votre téléphone Android en serveur local <strong>SFTP</strong>, <strong>FTPS explicite</strong> et
            <strong>FTP</strong> — le tout dans une console Material 3 sombre aux teintes ardoise. Développé en Kotlin et
            Jetpack Compose sur le Storage Access Framework. <strong>Aucun accès root requis.</strong>''')
rep('''              Download 1.0.8
              <span class="btn-meta">10.0 MB</span>''',
    '''              Télécharger 1.0.8
              <span class="btn-meta">10.0 MB</span>''')
rep('''              See it in action
              <svg class="icon" aria-hidden="true"><use href="#i-arrow-right"/></svg>''',
    '''              Voir en action
              <svg class="icon" aria-hidden="true"><use href="#i-arrow-right"/></svg>''')
rep('''          <ul class="hero-badges" aria-label="At a glance">
            <li>SFTP</li>
            <li>Explicit FTPS</li>
            <li>FTP</li>
            <li class="dim">Android 14+</li>
            <li class="dim">No root</li>
          </ul>''',
    '''          <ul class="hero-badges" aria-label="En bref">
            <li>SFTP</li>
            <li>FTPS explicite</li>
            <li>FTP</li>
            <li class="dim">Android 14+</li>
            <li class="dim">Aucun root</li>
          </ul>''')
rep('<span class="terminal-title">Quick client access</span>',
    '<span class="terminal-title">Accès client rapide</span>')
rep('''              <button class="copy-btn" type="button" data-copy="sftp -P 2222 android@192.168.1.50" data-label="Copy command">
                <svg class="icon" aria-hidden="true"><use href="#i-copy"/></svg>
                <span>Copy</span>
              </button>''',
    '''              <button class="copy-btn" type="button" data-copy="sftp -P 2222 android@192.168.1.50" data-label="Copier la commande">
                <svg class="icon" aria-hidden="true"><use href="#i-copy"/></svg>
                <span>Copier</span>
              </button>''')
rep('<p class="terminal-foot">Or scan the built-in QR code straight from the dashboard.</p>',
    '<p class="terminal-foot">Ou scannez le QR code intégré directement depuis le tableau de bord.</p>')
rep('alt="Nocturne storage and file browser screen"', 'alt="Écran Stockage et navigateur de fichiers de Nocturne"')
rep('alt="Nocturne server console dashboard with live telemetry"', 'alt="Tableau de bord de la console serveur Nocturne avec télémétrie en direct"')
rep('alt="Nocturne security and access screen"', 'alt="Écran Sécurité et accès de Nocturne"')

# ---------------------------------------------------------------- stats
rep('<section class="stats-band" aria-label="Nocturne at a glance">',
    '<section class="stats-band" aria-label="Nocturne en bref">')
rep('<span class="stat-t">protocols in one console</span>', '<span class="stat-t">protocoles dans une seule console</span>')
rep('<span class="stat-d">SFTP · explicit FTPS · FTP</span>', '<span class="stat-d">SFTP · FTPS explicite · FTP</span>')
rep('<span class="stat-t">root permissions needed</span>', '<span class="stat-t">permission root requise</span>')
rep('<span class="stat-d">Scoped storage via SAF</span>', '<span class="stat-d">Stockage cloisonné via SAF</span>')
rep('<span class="stat-t">local to your network</span>', '<span class="stat-t">local à votre réseau</span>')
rep('<span class="stat-d">No cloud, no account</span>', '<span class="stat-d">Aucun cloud, aucun compte</span>')
rep('<span class="stat-t">signed release APK</span>', '<span class="stat-t">APK de version signé</span>')
rep('<span class="stat-d">R8 minified · v1.0.8</span>', '<span class="stat-d">Minifié avec R8 · v1.0.8</span>')

# ---------------------------------------------------------------- features
rep('<p class="eyebrow">Features</p>', '<p class="eyebrow">Fonctionnalités</p>')
rep('<h2>Everything a pocket server needs.</h2>', '<h2>Tout ce qu’un serveur de poche doit offrir.</h2>')
rep('<p class="section-lead">One console for protocols, storage, security and history — designed for the phone in your pocket.</p>',
    '<p class="section-lead">Une seule console pour les protocoles, le stockage, la sécurité et l’historique — pensée pour le téléphone dans votre poche.</p>')

rep('<h3>Three protocols, one console</h3>', '<h3>Trois protocoles, une seule console</h3>')
rep('<p>Real protocol engines on their own ports: SFTP over SSH, explicit (and implicit) FTPS over TLS, and plain FTP. Each protocol has a live tile with listening state and port.</p>',
    '<p>De véritables moteurs de protocoles sur leurs propres ports&nbsp;: SFTP sur SSH, FTPS explicite (et implicite) sur TLS, et FTP simple. Chaque protocole dispose d’une tuile en direct avec son état d’écoute et son port.</p>')
rep('<li>Apache MINA SSHD for SFTP</li>', '<li>Apache MINA SSHD pour SFTP</li>')
rep('<li>Apache FtpServer for FTPS &amp; FTP</li>', '<li>Apache FtpServer pour FTPS et FTP</li>')
rep('<li>Per-protocol start / stop tiles</li>', '<li>Tuiles de démarrage / arrêt par protocole</li>')

rep('<h3>Live telemetry &amp; quick access</h3>', '<h3>Télémétrie en direct et accès rapide</h3>')
rep('<p>Active clients, receive and send throughput and session volume update in real time. A copy-ready connection command and a built-in QR code get clients connected in seconds.</p>',
    '<p>Clients actifs, débits de réception et d’envoi et volume de session se mettent à jour en temps réel. Une commande de connexion prête à copier et un QR code intégré connectent vos clients en quelques secondes.</p>')
rep('<li>Clients, receive, send &amp; volume counters</li>', '<li>Compteurs clients, réception, envoi et volume</li>')
rep('<li>One-tap copy of the SFTP command</li>', '<li>Copie de la commande SFTP en un geste</li>')
rep('<li>QR code for WinSCP, FileZilla, OpenSSH</li>', '<li>QR code pour WinSCP, FileZilla, OpenSSH</li>')

rep('<h3>SAF storage &amp; file browser</h3>', '<h3>Stockage SAF et navigateur de fichiers</h3>')
rep('<p>Choose any shared folder as the server root, read-only or read-write, through the Storage Access Framework. Browse it like a file manager — search, create folders, import, rename.</p>',
    '<p>Choisissez n’importe quel dossier partagé comme racine du serveur, en lecture seule ou en lecture-écriture, via le Storage Access Framework. Parcourez-le comme un gestionnaire de fichiers — recherche, création de dossiers, import, renommage.</p>')
rep('<li>Read-only or read &amp; write access</li>', '<li>Accès en lecture seule ou lecture-écriture</li>')
rep('<li>Search, sort and refresh in place</li>', '<li>Recherche, tri et actualisation sur place</li>')
rep('<li>Rename, delete and share from the list</li>', '<li>Renommer, supprimer et partager depuis la liste</li>')

rep('<h3>Transfer history &amp; activity log</h3>', '<h3>Historique des transferts et journal d’activité</h3>')
rep('<p>Every received and sent file is listed with protocol, size, path and timestamp — open, share or delete it, or clear history with confirmation. The audit log records sessions, files and alerts with severity badges.</p>',
    '<p>Chaque fichier reçu et envoyé est listé avec son protocole, sa taille, son chemin et son horodatage — ouvrez-le, partagez-le ou supprimez-le, ou effacez l’historique avec confirmation. Le journal d’audit consigne sessions, fichiers et alertes avec des badges de gravité.</p>')
rep('<li>Open, share &amp; delete received / sent files</li>', '<li>Ouvrir, partager et supprimer les fichiers reçus / envoyés</li>')
rep('<li>Filter by IP, protocol or message</li>', '<li>Filtrer par IP, protocole ou message</li>')
rep('<li>INFO, ALERTE, SÉCURITÉ, ERREUR levels</li>', '<li>Niveaux INFO, ALERTE, SÉCURITÉ, ERREUR</li>')

rep('<h3>Security &amp; access control</h3>', '<h3>Sécurité et contrôle d’accès</h3>')
rep('<p>Passwords are stored encrypted with PBKDF2-HMAC-SHA256, and you decide which authentication methods are allowed. SSH public keys, an editable TLS certificate, brute-force protection and firewall rules round it out.</p>',
    '<p>Les mots de passe sont chiffrés avec PBKDF2-HMAC-SHA256 et vous choisissez les méthodes d’authentification autorisées. Clés publiques SSH, certificat TLS modifiable, protection contre les attaques par force brute et règles de pare-feu complètent le tout.</p>')
rep('<li>Password and SSH public-key auth</li>', '<li>Mot de passe et clé publique SSH</li>')
rep('<li>Self-signed TLS certificate controls</li>', '<li>Contrôle du certificat TLS auto-signé</li>')
rep('<li>Brute-force guard after repeated failures</li>', '<li>Blocage après des échecs répétés</li>')

rep('<h3>Automation &amp; background service</h3>', '<h3>Automatisation et service d’arrière-plan</h3>')
rep('<p>mDNS / Bonjour announces the server on your Wi-Fi, low-latency mode keeps transfers responsive and idle auto-stop saves battery. A foreground service with persistent notification keeps it alive screen-off.</p>',
    '<p>mDNS / Bonjour annonce le serveur sur votre Wi-Fi, le mode faible latence garde les transferts réactifs et l’arrêt auto en cas d’inactivité économise la batterie. Un service de premier plan avec notification persistante le maintient actif écran éteint.</p>')
rep('<li>mDNS discovery &amp; idle auto-stop</li>', '<li>Découverte mDNS et arrêt auto en cas d’inactivité</li>')
rep('<li>Persistent notification + quick-settings tile</li>', '<li>Notification persistante + tuile d’accès rapide</li>')
rep('<li>1.0.8: lazy lists, isolated telemetry, R8</li>', '<li>1.0.8&nbsp;: listes paresseuses, télémétrie isolée, R8</li>')

# ---------------------------------------------------------------- screenshots
rep('<p class="eyebrow">Product tour</p>', '<p class="eyebrow">Visite du produit</p>')
rep('<h2>Designed in the dark.</h2>', '<h2>Conçu en mode sombre.</h2>')
rep('<p class="section-lead">Six screens, one calm palette: anthracite surfaces, pastel mint and periwinkle accents, generous spacing and readable monospace details.</p>',
    '<p class="section-lead">Six écrans, une palette sereine&nbsp;: surfaces anthracite, accents menthe pastel et bleu pervenche, espacement généreux et détails monospace lisibles.</p>')

shots = [
    ("01-server.png",
     ('<button class="shot-card reveal" type="button" data-shot="assets/screenshots/01-server.png" data-title="Server console" data-caption="Live status, telemetry, start / stop control and quick client access.">',
      '<button class="shot-card reveal" type="button" data-shot="assets/screenshots/01-server.png" data-title="Console serveur" data-caption="État en direct, télémétrie, contrôle démarrer / arrêter et accès client rapide.">'),
     ('alt="Server console screen: listening status, clients, throughput and quick access command"',
      'alt="Écran Console serveur : état d’écoute, clients, débits et commande d’accès rapide"'),
     ('<span class="shot-name">Server console</span>', '<span class="shot-name">Console serveur</span>'),
     ('<span class="shot-desc">Live status, telemetry and quick client access</span>',
      '<span class="shot-desc">État en direct, télémétrie et accès client rapide</span>')),
    ("02-protocols.png",
     ('<button class="shot-card reveal" type="button" data-shot="assets/screenshots/02-protocols.png" data-title="Protocols &amp; automation" data-caption="SFTP, FTPS and FTP tiles with ports and listening state, plus mDNS and idle auto-stop.">',
      '<button class="shot-card reveal" type="button" data-shot="assets/screenshots/02-protocols.png" data-title="Protocoles et automatisation" data-caption="Tuiles SFTP, FTPS et FTP avec ports et état d’écoute, plus mDNS et arrêt auto en cas d’inactivité.">'),
     ('alt="Protocols screen: SFTP, FTPS with explicit and implicit choice, FTP, and automation options"',
      'alt="Écran Protocoles : SFTP, FTPS avec choix explicite ou implicite, FTP et options d’automatisation"'),
     ('<span class="shot-name">Protocols &amp; automation</span>', '<span class="shot-name">Protocoles et automatisation</span>'),
     ('<span class="shot-desc">SFTP, FTPS / FTP tiles, mDNS and idle auto-stop</span>',
      '<span class="shot-desc">Tuiles SFTP, FTPS / FTP, mDNS et arrêt auto en cas d’inactivité</span>')),
    ("03-storage.png",
     ('<button class="shot-card reveal" type="button" data-shot="assets/screenshots/03-storage.png" data-title="Storage &amp; files" data-caption="Shared folder access mode, file browser toolbar and the SAF-backed file list.">',
      '<button class="shot-card reveal" type="button" data-shot="assets/screenshots/03-storage.png" data-title="Stockage et fichiers" data-caption="Mode d’accès au dossier partagé, barre d’outils du navigateur et liste de fichiers adossée au SAF.">'),
     ('alt="Storage screen: shared folder controls and file browser listing folders and image files"',
      'alt="Écran Stockage : contrôles du dossier partagé et navigateur listant dossiers et images"'),
     ('<span class="shot-name">Storage &amp; files</span>', '<span class="shot-name">Stockage et fichiers</span>'),
     ('<span class="shot-desc">SAF shared folder, file browser and quick actions</span>',
      '<span class="shot-desc">Dossier partagé SAF, navigateur de fichiers et actions rapides</span>')),
    ("04-transfers.png",
     ('<button class="shot-card reveal" type="button" data-shot="assets/screenshots/04-transfers.png" data-title="Transfer history" data-caption="Received and sent files with open, share and delete actions, filters and clear history.">',
      '<button class="shot-card reveal" type="button" data-shot="assets/screenshots/04-transfers.png" data-title="Historique des transferts" data-caption="Fichiers reçus et envoyés avec actions ouvrir, partager et supprimer, filtres et effacement de l’historique.">'),
     ('alt="Transfer history screen: received and sent files with open, share and delete buttons"',
      'alt="Écran Historique des transferts : fichiers reçus et envoyés avec boutons ouvrir, partager et supprimer"'),
     ('<span class="shot-name">Transfer history</span>', '<span class="shot-name">Historique des transferts</span>'),
     ('<span class="shot-desc">Received and sent files with open, share and delete</span>',
      '<span class="shot-desc">Fichiers reçus et envoyés avec ouvrir, partager et supprimer</span>')),
    ("05-security.png",
     ('<button class="shot-card reveal" type="button" data-shot="assets/screenshots/05-security.png" data-title="Security &amp; access" data-caption="Encrypted credentials, allowed authentication methods and brute-force protection.">',
      '<button class="shot-card reveal" type="button" data-shot="assets/screenshots/05-security.png" data-title="Sécurité et accès" data-caption="Identifiants chiffrés, méthodes d’authentification autorisées et protection contre la force brute.">'),
     ('alt="Security screen: encrypted credentials form and allowed access methods"',
      'alt="Écran Sécurité : formulaire d’identifiants chiffrés et méthodes d’accès autorisées"'),
     ('<span class="shot-name">Security &amp; access</span>', '<span class="shot-name">Sécurité et accès</span>'),
     ('<span class="shot-desc">Encrypted credentials, auth methods and protection</span>',
      '<span class="shot-desc">Identifiants chiffrés, méthodes d’authentification et protection</span>')),
    ("06-logs.png",
     ('<button class="shot-card reveal" type="button" data-shot="assets/screenshots/06-logs.png" data-title="Activity log" data-caption="Sessions, file events and security alerts with severity badges, filters and a confirmed clear action.">',
      '<button class="shot-card reveal" type="button" data-shot="assets/screenshots/06-logs.png" data-title="Journal d’activité" data-caption="Sessions, événements fichiers et alertes de sécurité avec badges de gravité, filtres et effacement confirmé.">'),
     ('alt="Activity log screen: entries with severity badges, IP address, protocol and timestamps"',
      'alt="Écran Journal d’activité : entrées avec badges de gravité, adresse IP, protocole et horodatages"'),
     ('<span class="shot-name">Activity log</span>', '<span class="shot-name">Journal d’activité</span>'),
     ('<span class="shot-desc">Severity badges, filters and confirmed clear action</span>',
      '<span class="shot-desc">Badges de gravité, filtres et effacement confirmé</span>')),
]
for _, *pairs in shots:
    for old, new in pairs:
        rep(old, new)

rep('<span>These images are high-fidelity mockups of the 1.0.8 Jetpack Compose UI, rendered from the self-contained HTML/CSS source in <code>docs/mockups/nocturne-mockup.html</code>. No Android device or emulator was attached when they were produced. The app UI is in French, as in production.</span>',
    '<span>Ces images sont des maquettes haute fidélité de l’interface Jetpack Compose 1.0.8, rendues à partir de la source HTML/CSS autonome dans <code>docs/mockups/nocturne-mockup.html</code>. Aucun appareil ni émulateur Android n’était connecté lors de leur production. L’interface de l’application est en français, comme en production.</span>')

# ---------------------------------------------------------------- security
rep('<p class="eyebrow">Security</p>', '<p class="eyebrow">Sécurité</p>')
rep('<h2>Locked down by default.</h2>', '<h2>Verrouillé par défaut.</h2>')
rep('<p class="section-lead">A file server on your phone should not be a door left open. Nocturne keeps credentials encrypted, lets you choose exactly which ways in are allowed and watches for brute-force attempts.</p>',
    '<p class="section-lead">Un serveur de fichiers sur votre téléphone ne doit pas être une porte laissée ouverte. Nocturne chiffre vos identifiants, vous laisse choisir précisément les accès autorisés et surveille les tentatives de force brute.</p>')

rep('<div><strong>Encrypted credentials</strong><span>Password hashed with PBKDF2-HMAC-SHA256 and stored encrypted on device.</span></div>',
    '<div><strong>Identifiants chiffrés</strong><span>Mot de passe haché avec PBKDF2-HMAC-SHA256 et stocké chiffré sur l’appareil.</span></div>')
rep('<div><strong>SSH public-key authentication</strong><span>Add your Ed25519, RSA or ECDSA public key and connect to SFTP without a password.</span></div>',
    '<div><strong>Authentification par clé publique SSH</strong><span>Ajoutez votre clé publique Ed25519, RSA ou ECDSA et connectez-vous en SFTP sans mot de passe.</span></div>')
rep('<div><strong>TLS certificate controls</strong><span>Inspect, regenerate or replace the self-signed certificate used by FTPS, with separate public key (SSH) and certificate tabs.</span></div>',
    '<div><strong>Contrôle du certificat TLS</strong><span>Inspectez, régénérez ou remplacez le certificat auto-signé utilisé par FTPS, avec des onglets séparés pour la clé publique (SSH) et le certificat.</span></div>')
rep('<div><strong>Brute-force guard &amp; firewall</strong><span>Repeated failed logins get the source IP blocked temporarily; firewall rules restrict who can reach the server.</span></div>',
    '<div><strong>Anti-force brute et pare-feu</strong><span>Les échecs de connexion répétés bloquent temporairement l’IP source&nbsp;; des règles de pare-feu limitent qui peut atteindre le serveur.</span></div>')
rep('<div><strong>Per-method access switches</strong><span>Enable or disable password and public-key methods independently, and watch every attempt in the activity log.</span></div>',
    '<div><strong>Interrupteurs d’accès par méthode</strong><span>Activez ou désactivez indépendamment les méthodes mot de passe et clé publique, et suivez chaque tentative dans le journal d’activité.</span></div>')

rep('<aside class="vault-card reveal" aria-label="Access policy summary">', '<aside class="vault-card reveal" aria-label="Résumé de la politique d’accès">')
rep('''              <h3>Access policy</h3>
              <p>How Nocturne protects the door</p>''',
    '''              <h3>Politique d’accès</h3>
              <p>Comment Nocturne protège la porte</p>''')
rep('<span class="pill pill-mint vault-pill"><span class="dot"></span> Protected</span>',
    '<span class="pill pill-mint vault-pill"><span class="dot"></span> Protégé</span>')
rep('''              <strong>Password login</strong>
              <span>PBKDF2-HMAC-SHA256 · encrypted at rest</span>''',
    '''              <strong>Connexion par mot de passe</strong>
              <span>PBKDF2-HMAC-SHA256 · chiffré au repos</span>''')
rep('''              <strong>SSH public key</strong>
              <span>SFTP · Ed25519 / RSA / ECDSA</span>''',
    '''              <strong>Clé publique SSH</strong>
              <span>SFTP · Ed25519 / RSA / ECDSA</span>''')
rep('''              <strong>FTPS encryption</strong>
              <span>Explicit TLS after AUTH · implicit available</span>''',
    '''              <strong>Chiffrement FTPS</strong>
              <span>TLS explicite après AUTH · implicite disponible</span>''')
rep('''              <strong>Plain FTP</strong>
              <span>Disabled by default · opt-in only</span>''',
    '''              <strong>FTP simple</strong>
              <span>Désactivé par défaut · sur activation uniquement</span>''')
rep('<p><strong>Failed attempts are logged.</strong> After repeated failures the source IP is blocked temporarily and a <code>SÉCURITÉ</code> entry appears in the activity log.</p>',
    '<p><strong>Les tentatives échouées sont journalisées.</strong> Après plusieurs échecs, l’IP source est temporairement bloquée et une entrée <code>SÉCURITÉ</code> apparaît dans le journal d’activité.</p>')

# ---------------------------------------------------------------- stack
rep('<p class="eyebrow">Under the hood</p>', '<p class="eyebrow">Sous le capot</p>')
rep('<h2>Modern Android, end to end.</h2>', '<h2>Android moderne, de bout en bout.</h2>')
rep('<p class="section-lead">Kotlin and Jetpack Compose all the way down, proven protocol engines underneath, and an R8-shrunk release build with a baseline profile.</p>',
    '<p class="section-lead">Kotlin et Jetpack Compose de haut en bas, des moteurs de protocoles éprouvés en dessous, et une version release réduite par R8 avec un baseline profile.</p>')

rep('<span class="stack-v">Language &amp; coroutines</span>', '<span class="stack-v">Langage et coroutines</span>')
rep('<span class="stack-v">Declarative UI · Material 3</span>', '<span class="stack-v">UI déclarative · Material 3</span>')
rep('<span class="stack-v">SFTP engine &amp; SFTP subsystem</span>', '<span class="stack-v">Moteur SFTP et sous-système SFTP</span>')
rep('<span class="stack-v">Explicit FTPS &amp; FTP engine</span>', '<span class="stack-v">Moteur FTPS explicite et FTP</span>')
rep('<span class="stack-v">EdDSA, TLS &amp; cryptography</span>', '<span class="stack-v">EdDSA, TLS et cryptographie</span>')
rep('<span class="stack-v">Scoped storage, no root</span>', '<span class="stack-v">Stockage cloisonné, sans root</span>')
rep('<span class="stack-v">Dependency injection</span>', '<span class="stack-v">Injection de dépendances</span>')
rep('<span class="stack-v">Shrinking &amp; startup performance</span>', '<span class="stack-v">Réduction et démarrage rapide</span>')

rep('<div class="specs-bar" aria-label="Build facts">', '<div class="specs-bar" aria-label="Données de build">')
rep('<span><em>Target</em> SDK 35</span>', '<span><em>Cible</em> SDK 35</span>')
rep('<span class="release-tag">New in 1.0.8</span>', '<span class="release-tag">Nouveau dans la 1.0.8</span>')
rep('<p>Isolated telemetry recomposition so the dashboard no longer redraws the whole screen, lazy lists and a cached SAF file browser, plus a minified R8 release build with a baseline profile. The APK drops to roughly 10 MB.</p>',
    '<p>Recomposition isolée de la télémétrie pour que le tableau de bord ne redessine plus tout l’écran, listes paresseuses et navigateur de fichiers SAF mis en cache, plus une version release minifiée par R8 avec un baseline profile. L’APK passe à environ 10 Mo.</p>')

# ---------------------------------------------------------------- download
rep('<p class="eyebrow">Download</p>', '<p class="eyebrow">Téléchargement</p>')
rep('<h2>Take Nocturne for a spin.</h2>', '<h2>Essayez Nocturne.</h2>')
rep('<p class="section-lead">Version 1.0.8 — signed release APK for Android 14 and newer. Everything runs on your phone and your local network.</p>',
    '<p class="section-lead">Version 1.0.8 — APK de version signé pour Android 14 et plus récent. Tout fonctionne sur votre téléphone et votre réseau local.</p>')
rep('''              Download APK
              <span class="btn-meta">10.0 MB</span>''',
    '''              Télécharger l’APK
              <span class="btn-meta">10.0 MB</span>''')
rep('''              Release notes
              <svg class="icon" aria-hidden="true"><use href="#i-external"/></svg>''',
    '''              Notes de version
              <svg class="icon" aria-hidden="true"><use href="#i-external"/></svg>''')
rep('<span>The repository and the release APK are public — no GitHub account is required to download.</span>',
    '<span>Le dépôt et l’APK de version sont publics — aucun compte GitHub n’est requis pour télécharger.</span>')

rep('''                <strong>Uninstall an existing debug build</strong>
                <p>The release APK is signed with its own release key and cannot be installed over the debug version. Uninstalling resets app settings.</p>''',
    '''                <strong>Désinstallez une éventuelle version debug</strong>
                <p>L’APK de version est signé avec sa propre clé de release et ne peut pas être installé par-dessus la version debug. La désinstallation réinitialise les paramètres de l’application.</p>''')
rep('''                <strong>Download the APK on the phone</strong>
                <p>Open the GitHub release page, download <code>nocturne-1.0.8-release.apk</code>, then allow installation from that source when prompted.</p>''',
    '''                <strong>Téléchargez l’APK sur le téléphone</strong>
                <p>Ouvrez la page de version GitHub, téléchargez <code>nocturne-1.0.8-release.apk</code>, puis autorisez l’installation depuis cette source lorsque cela vous est demandé.</p>''')
rep('''                <strong>Start the server and connect</strong>
                <p>Pick a shared folder, start the server, then copy the <code>sftp</code> command or scan the QR code from a computer on the same Wi-Fi.</p>''',
    '''                <strong>Démarrez le serveur et connectez-vous</strong>
                <p>Choisissez un dossier partagé, démarrez le serveur, puis copiez la commande <code>sftp</code> ou scannez le QR code depuis un ordinateur sur le même Wi-Fi.</p>''')

rep('<span>Release APK · Android 14+</span>', '<span>APK de version · Android 14+</span>')
rep('<div><dt>Package</dt><dd><code>com.droidserver.pro</code></dd></div>', '<div><dt>Package</dt><dd><code>com.droidserver.pro</code></dd></div>')
rep('<div><dt>Min. Android</dt><dd>Android 14 · API 34</dd></div>', '<div><dt>Android minimum</dt><dd>Android 14 · API 34</dd></div>')
rep('<div><dt>Target SDK</dt><dd>API 35</dd></div>', '<div><dt>SDK cible</dt><dd>API 35</dd></div>')
rep('<div><dt>File size</dt><dd>10,492,943 bytes</dd></div>', '<div><dt>Taille du fichier</dt><dd>10&nbsp;492&nbsp;943 octets</dd></div>')
rep('<button class="copy-btn" type="button" data-copy="a74a1d0e842d869dacfb9c616d8ec359adf6c3d75c733c2755e131ed98da3f30" data-label="Copy checksum" aria-label="Copy SHA-256 checksum">',
    '<button class="copy-btn" type="button" data-copy="a74a1d0e842d869dacfb9c616d8ec359adf6c3d75c733c2755e131ed98da3f30" data-label="Copier la somme de contrôle" aria-label="Copier la somme de contrôle SHA-256">')
rep('''            View repository on GitHub
            <svg class="icon" aria-hidden="true"><use href="#i-external"/></svg>''',
    '''            Voir le dépôt sur GitHub
            <svg class="icon" aria-hidden="true"><use href="#i-external"/></svg>''')

# ---------------------------------------------------------------- FAQ
rep('<h2>Good to know.</h2>', '<h2>Bon à savoir.</h2>')
faq = [
    ('Does Nocturne require root? ',
     'Nocturne a-t-il besoin du root&nbsp;? ',
     'No. Storage goes through Android\'s Storage Access Framework: you pick a shared folder and Nocturne reads and writes inside that scope only, exactly like a document provider app.',
     'Non. Le stockage passe par le Storage Access Framework d’Android&nbsp;: vous choisissez un dossier partagé et Nocturne lit et écrit uniquement dans ce périmètre, exactement comme une application de fournisseur de documents.'),
    ('What is the difference between SFTP, FTPS and FTP? ',
     'Quelle est la différence entre SFTP, FTPS et FTP&nbsp;? ',
     'SFTP runs over SSH (default port 2222) and supports password or public-key login. FTPS is FTP wrapped in TLS (default port 2121) — explicit TLS is recommended, implicit TLS is also selectable. Plain FTP (default port 2122) is disabled by default and only enabled if you opt in.',
     'SFTP passe par SSH (port par défaut 2222) et accepte une connexion par mot de passe ou par clé publique. FTPS est FTP enveloppé dans TLS (port par défaut 2121) — le TLS explicite est recommandé, le TLS implicite est aussi sélectionnable. Le FTP simple (port par défaut 2122) est désactivé par défaut et ne s’active que si vous le choisissez.'),
    ('Why can\'t I install the release APK over the debug build? ',
     'Pourquoi impossible d’installer l’APK de version par-dessus la version debug&nbsp;? ',
     'Android only lets an app update another build signed with the same key. The debug APK and the release APK use different signing keys, so Android refuses the install. Uninstall the debug app first — app settings will be reset.',
     'Android n’autorise une application à mettre à jour une autre version que si elles sont signées avec la même clé. Les APK debug et release utilisent des clés de signature différentes, Android refuse donc l’installation. Désinstallez d’abord l’application debug — les paramètres seront réinitialisés.'),
    ('Does it keep serving with the screen off? ',
     'Le serveur continue-t-il de fonctionner écran éteint&nbsp;? ',
     'Yes. Nocturne runs a foreground service with a persistent notification and a quick-settings tile, so it keeps running in the background on Android 14+. You can stop the server straight from the notification.',
     'Oui. Nocturne exécute un service de premier plan avec une notification persistante et une tuile d’accès rapide, il reste donc actif en arrière-plan sur Android 14+. Vous pouvez arrêter le serveur directement depuis la notification.'),
    ('Where do transferred files go? ',
     'Où vont les fichiers transférés&nbsp;? ',
     'Files land in the shared folder you selected in the Storage tab. The Transfers tab lists received and sent files with their protocol, size and path, so you can open, share or delete them directly from the app.',
     'Les fichiers arrivent dans le dossier partagé sélectionné dans l’onglet Stockage. L’onglet Transferts liste les fichiers reçus et envoyés avec leur protocole, leur taille et leur chemin, pour les ouvrir, les partager ou les supprimer directement depuis l’application.'),
    ('Is my data sent to any cloud service? ',
     'Mes données sont-elles envoyées vers un service cloud&nbsp;? ',
     'No. Nocturne is a local server: clients connect directly to your phone\'s IP address on your Wi-Fi network. There is no account, no analytics and no cloud relay; logs and transfer history stay on the device.',
     'Non. Nocturne est un serveur local&nbsp;: les clients se connectent directement à l’adresse IP de votre téléphone sur votre réseau Wi-Fi. Aucun compte, aucune analyse et aucun relais cloud&nbsp;; journaux et historique des transferts restent sur l’appareil.'),
    ('Why are the screenshots mockups? ',
     'Pourquoi les captures d’écran sont-elles des maquettes&nbsp;? ',
     'The screenshots are high-fidelity HTML/CSS mockups of the 1.0.8 Jetpack Compose interface rendered to PNG, produced without an attached device or emulator. The source lives in <code>docs/mockups/nocturne-mockup.html</code> and every screen matches the palette, typography, layout and French UI copy of the app.',
     'Les captures sont des maquettes HTML/CSS haute fidélité de l’interface Jetpack Compose 1.0.8 rendues en PNG, produites sans appareil ni émulateur connecté. La source se trouve dans <code>docs/mockups/nocturne-mockup.html</code> et chaque écran correspond à la palette, à la typographie, à la mise en page et aux textes français de l’application.'),
]
for old_s, new_s, old_p, new_p in faq:
    rep('<summary>' + old_s + '<svg', '<summary>' + new_s + '<svg')
    rep('<p>' + old_p + '</p>', '<p>' + new_p + '</p>')

# ---------------------------------------------------------------- footer
rep('<p>Your phone, a private file server. Dark Material 3 console for SFTP, explicit FTPS and FTP on Android 14+.</p>',
    '<p>Votre téléphone, un serveur de fichiers privé. Console Material 3 sombre pour SFTP, FTPS explicite et FTP sur Android 14+.</p>')
rep('''        <h4>Explore</h4>
        <a href="#features">Features</a>
        <a href="#screenshots">Screenshots</a>
        <a href="#security">Security</a>
        <a href="#stack">Tech stack</a>
        <a href="#faq">FAQ</a>''',
    '''        <h4>Explorer</h4>
        <a href="#features">Fonctionnalités</a>
        <a href="#screenshots">Captures d’écran</a>
        <a href="#security">Sécurité</a>
        <a href="#stack">Stack technique</a>
        <a href="#faq">FAQ</a>''')
rep('''        <h4>Project</h4>
        <a href="https://github.com/Emellane/Nocturne" target="_blank" rel="noopener">GitHub repository</a>
        <a href="https://github.com/Emellane/Nocturne/releases/tag/v1.0.8" target="_blank" rel="noopener">Release v1.0.8</a>
        <a href="https://github.com/Emellane/Nocturne#screenshots" target="_blank" rel="noopener">README gallery</a>
        <a href="https://github.com/sponsors/Emellane" target="_blank" rel="noopener">Sponsor on GitHub</a>
        <a href="#download">Download APK</a>''',
    '''        <h4>Projet</h4>
        <a href="https://github.com/Emellane/Nocturne" target="_blank" rel="noopener">Dépôt GitHub</a>
        <a href="https://github.com/Emellane/Nocturne/releases/tag/v1.0.8" target="_blank" rel="noopener">Version v1.0.8</a>
        <a href="https://github.com/Emellane/Nocturne#screenshots" target="_blank" rel="noopener">Galerie du README</a>
        <a href="https://github.com/sponsors/Emellane" target="_blank" rel="noopener">Soutenir sur GitHub</a>
        <a href="#download">Télécharger l’APK</a>''')
rep('<span>© 2026 Nocturne · Public repository on GitHub.</span>',
    '<span>© 2026 Nocturne · Dépôt public sur GitHub.</span>')
rep('<span class="footer-fine">Screenshots are high-fidelity mockups of the 1.0.8 UI.</span>',
    '<span class="footer-fine">Les captures d’écran sont des maquettes haute fidélité de l’interface 1.0.8.</span>')

# ---------------------------------------------------------------- lightbox
rep('<dialog class="lightbox" id="lightbox" aria-label="Screenshot viewer">',
    '<dialog class="lightbox" id="lightbox" aria-label="Visionneuse de captures d’écran">')
rep('aria-label="Close screenshot viewer"', 'aria-label="Fermer la visionneuse de captures d’écran"')
rep('aria-label="Previous screenshot"', 'aria-label="Capture précédente"')
rep('aria-label="Next screenshot"', 'aria-label="Capture suivante"')

def main() -> int:
    parser = argparse.ArgumentParser(
        description="Build site/fr.html from site/index.html with exact, checked translations."
    )
    parser.add_argument(
        "--check",
        action="store_true",
        help="verify that site/fr.html is up to date without writing it",
    )
    args = parser.parse_args()

    target = SITE / "fr.html"
    if args.check:
        current = target.read_text(encoding="utf-8") if target.is_file() else None
        if current != html:
            print("site/fr.html is out of date; run: python scripts/build_site.py", file=sys.stderr)
            return 1
        print("site/fr.html is up to date.")
        return 0

    with target.open("w", encoding="utf-8", newline="\n") as handle:
        handle.write(html)
    print("fr.html written:", len(html), "chars,", html.count("\n") + 1, "lines")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
