# SPDX-License-Identifier: GPL-3.0-only
"""All texts of MyTV Live: generates res/values*/strings.xml, so every language has every key.

    python tools/strings.py            (writes android/app/src/main/res)

The table below has the source texts: en (default and fallback), nl, de, fr. More languages can later be added as
one file each in tools/strings/<language tag>.json ({"_tag", "_name", "strings": {key: text}, "arrays": {...}}),
checked here against the English keys and placeholders. Add or change a text in the table, run this, and commit both.
A text ending in _sub is the one-line explanation under a setting (_lead: a wizard step's line under its title, full width): keep it short enough for one line on a 1080p TV
in every language (tools/check_subtitles.py measures them).
"""
import json, os, re, sys

RES = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'android', 'app', 'src', 'main', 'res')
L = ['en', 'nl', 'de', 'fr']
S = {
'app_name': ['MyTV Live'] * 4,
# setup wizard
'wel_title': ['Welcome to MyTV Live', 'Welkom bij MyTV Live', 'Willkommen bei MyTV Live', 'Bienvenue dans MyTV Live'],
'wel_intro_text': [
    'MyTV Live plays your own IPTV subscription: zapping, favourites, the TV guide and catch-up, calm and clear. The app contains no channels; they come from your own provider.',
    'MyTV Live speelt je eigen IPTV-abonnement af: zappen, favorieten, de tv-gids en terugkijken, rustig en overzichtelijk. Er zitten geen zenders in de app; die komen van je eigen aanbieder.',
    'MyTV Live spielt dein eigenes IPTV-Abo ab: Umschalten, Favoriten, TV-Programm und Replay, ruhig und übersichtlich. Die App enthält keine Sender; sie kommen von deinem eigenen Anbieter.',
    'MyTV Live lit ton propre abonnement IPTV : zapping, favoris, guide TV et replay, calme et clair. L’appli ne contient aucune chaîne ; elles viennent de ton propre fournisseur.',
],
'wel_steps': ['Three steps', 'Drie stappen', 'Drei Schritte', 'Trois étapes'],
'wel_step_language': ['The language of the app', 'De taal van de app', 'Die Sprache der App', 'La langue de l’appli'],
'wel_step_subscription': ['The details of your provider', 'De gegevens van je aanbieder', 'Die Daten deines Anbieters', 'Les données de ton fournisseur'],
'wel_step_channels': ['The countries you want to see', 'De landen die je wilt zien', 'Die Länder, die du sehen möchtest', 'Les pays que tu veux voir'],
'wel_later': ['Everything can be changed later in Settings.', 'Alles kun je later wijzigen in Instellingen.', 'Alles lässt sich später in den Einstellungen ändern.', 'Tout se modifie plus tard dans les Paramètres.'],
'step_channels': ['Channels', 'Zenders', 'Sender', 'Chaînes'],
'tip_list': ['The channel list, with search, TV guide and settings', 'De zenderlijst, met zoeken, tv-gids en instellingen', 'Die Senderliste, mit Suche, TV-Programm und Einstellungen', 'La liste des chaînes, avec recherche, guide TV et paramètres'],
'tip_zap': ['To the next or previous channel', 'Naar de volgende of vorige zender', 'Zum nächsten oder vorigen Sender', 'Chaîne suivante ou précédente'],
'tip_options': ['Options: sound, subtitles, favourite', 'Opties: geluid, ondertitels, favoriet', 'Optionen: Ton, Untertitel, Favorit', 'Options : son, sous-titres, favori'],
'tip_info': ['What is on now and next', 'Wat er nu en straks is', 'Was jetzt und danach läuft', 'Ce qui passe maintenant et ensuite'],
'tip_guide': ['The TV guide', 'De tv-gids', 'Das TV-Programm', 'Le guide TV'],
'done_guide': ['The TV guide is being fetched, that can take a few minutes…', 'De tv-gids wordt opgehaald, dat kan enkele minuten duren…', 'Das TV-Programm wird geladen, das kann einige Minuten dauern…', 'Le guide TV se charge, cela peut prendre quelques minutes…'],
'wel_watch': ['Watch TV', 'TV kijken', 'Fernsehen', 'Regarder la TV'],
'wel_back': ['Back', 'Terug', 'Zurück', 'Retour'],
'wel_next': ['Next', 'Volgende', 'Weiter', 'Suivant'],
'wel_start': ['Start', 'Beginnen', 'Los geht’s', 'Commencer'],
'retry': ['Try again', 'Opnieuw proberen', 'Erneut versuchen', 'Réessayer'],
'step_language': ['Language', 'Taal', 'Sprache', 'Langue'],
'step_language_lead': ['Which language should the app use?', 'In welke taal wil je de app?', 'In welcher Sprache soll die App sein?', 'Dans quelle langue veux-tu l’appli ?'],
'language_auto': ['Same as the TV (%1$s)', 'Zoals de tv (%1$s)', 'Wie der Fernseher (%1$s)', 'Comme le téléviseur (%1$s)'],
'step_subscription': ['Subscription', 'Abonnement', 'Abo', 'Abonnement'],
'step_subscription_lead': [
    'Fill in your provider’s details, on your phone or with the remote.',
    'Vul de gegevens van je aanbieder in, op je telefoon of met de afstandsbediening.',
    'Gib die Daten deines Anbieters ein, auf dem Handy oder mit der Fernbedienung.',
    'Saisis les données de ton fournisseur, sur ton téléphone ou avec la télécommande.',
],
'step_countries': ['Countries', 'Landen', 'Länder', 'Pays'],
'step_countries_lead': [
    'Your list has channels from many countries. Which ones do you want to see?',
    'Je lijst heeft zenders uit veel landen. Welke wil je zien?',
    'Deine Liste hat Sender aus vielen Ländern. Welche möchtest du sehen?',
    'Ta liste contient des chaînes de nombreux pays. Lesquels veux-tu voir ?',
],
'countries_working': ['Looking for countries…', 'Landen zoeken…', 'Länder werden gesucht…', 'Recherche des pays…'],
'countries_summary': ['You see %1$s of %2$s channels', 'Je ziet %1$s van %2$s zenders', 'Du siehst %1$s von %2$s Sendern', 'Tu vois %1$s chaînes sur %2$s'],
'countries_channels': ['%1$s channels', '%1$s zenders', '%1$s Sender', '%1$s chaînes'],
'countries_none': ['Other', 'Overig', 'Sonstige', 'Autres'],
'found_guide': ['TV guide', 'tv-gids', 'TV-Programm', 'guide TV'],
'found_catchup': ['catch-up on %1$s', 'terugkijken op %1$s', 'Replay bei %1$s', 'replay sur %1$s'],
'found_until': ['valid until %1$s', 'geldig tot %1$s', 'gültig bis %1$s', 'valable jusqu’au %1$s'],
'countries_all_sub': ['Also countries added later', 'Ook later toegevoegde landen', 'Auch später hinzugefügte', 'Aussi les pays ajoutés plus tard'],
'countries_for_you': ['For you', 'Voor jou', 'Für dich', 'Pour toi'],
'countries_countries': ['Other countries', 'Andere landen', 'Andere Länder', 'Autres pays'],
'countries_areas': ['Regions', 'Regio’s', 'Regionen', 'Régions'],
'countries_themes': ['Themes and other', 'Thema’s en overig', 'Themen und Sonstiges', 'Thèmes et autres'],
'area_latin_america': ['Latin America', 'Latijns-Amerika', 'Lateinamerika', 'Amérique latine'],
'area_africa': ['Africa', 'Afrika', 'Afrika', 'Afrique'],
'area_asia': ['Asia', 'Azië', 'Asien', 'Asie'],
'area_balkan': ['Balkans', 'Balkan', 'Balkan', 'Balkans'],
'area_caribbean': ['Caribbean', 'Caribisch gebied', 'Karibik', 'Caraïbes'],
'area_europe': ['Europe', 'Europa', 'Europa', 'Europe'],
'area_north_america': ['North America', 'Noord-Amerika', 'Nordamerika', 'Amérique du Nord'],
'theme_adults': ['Adults (18+)', 'Volwassenen (18+)', 'Erwachsene (18+)', 'Adultes (18+)'],
'countries_all': ['All channels', 'Alle zenders', 'Alle Sender', 'Toutes les chaînes'],
'on_value': ['On', 'Aan', 'An', 'Oui'],
'off_value': ['Off', 'Uit', 'Aus', 'Non'],
'step_done': ['All set', 'Klaar', 'Fertig', 'C’est prêt'],
'step_done_lead': ['This is how the remote works while watching.', 'Zo werkt de afstandsbediening tijdens het kijken.', 'So funktioniert die Fernbedienung beim Fernsehen.', 'Voici la télécommande pendant que tu regardes.'],
# adding a subscription
'add_xtream': ['Xtream Codes'] * 4,
'add_xtream_sub': ['Server, user name and password', 'Server, gebruikersnaam en wachtwoord', 'Server, Benutzername und Passwort', 'Serveur, nom d’utilisateur et mot de passe'],
'add_m3u': ['M3U link', 'M3U-link', 'M3U-Link', 'Lien M3U'],
'add_m3u_sub': ['A web address you got from your provider', 'Een adres dat je van je aanbieder kreeg', 'Eine Adresse von deinem Anbieter', 'Une adresse fournie par ton fournisseur'],
'field_server': ['Server', 'Server', 'Server', 'Serveur'],
'field_server_hint': ['For example http://example.com:8080', 'Bijvoorbeeld http://example.com:8080', 'Zum Beispiel http://example.com:8080', 'Par exemple http://example.com:8080'],
'field_user': ['User name', 'Gebruikersnaam', 'Benutzername', 'Nom d’utilisateur'],
'field_password': ['Password', 'Wachtwoord', 'Passwort', 'Mot de passe'],
'field_url': ['Address', 'Adres', 'Adresse', 'Adresse'],
'field_url_hint': ['Starts with http:// or https://', 'Begint met http:// of https://', 'Beginnt mit http:// oder https://', 'Commence par http:// ou https://'],
'field_empty': ['Not filled in yet', 'Nog niet ingevuld', 'Noch nicht ausgefüllt', 'Pas encore rempli'],
'load_channels': ['Load channels', 'Zenders inladen', 'Sender laden', 'Charger les chaînes'],
'err_fill_in': ['Fill in all fields first.', 'Vul eerst alle velden in.', 'Fülle zuerst alle Felder aus.', 'Remplis d’abord tous les champs.'],
# phone: QR code on the TV
'phone_qr_title': ['Easier with your phone', 'Makkelijker met je telefoon', 'Einfacher mit dem Handy', 'Plus simple avec ton téléphone'],
'phone_qr_text': ['Scan the code and fill it in there', 'Scan de code en vul het daar in', 'Scanne den Code und fülle es dort aus', 'Scanne le code et remplis-le là'],
'phone_address_label': ['Address', 'Adres', 'Adresse', 'Adresse'],
'phone_code_label': ['Code', 'Code', 'Code', 'Code'],
# phone: the page on the phone
'phone_page_title': ['Add your subscription', 'Abonnement toevoegen', 'Abo hinzufügen', 'Ajouter ton abonnement'],
'phone_page_intro': [
    'Fill it in here; the TV takes it over and loads the channels.',
    'Vul het hier in; de tv neemt het over en laadt de zenders.',
    'Fülle es hier aus; der Fernseher übernimmt es und lädt die Sender.',
    'Remplis-le ici ; le téléviseur le reprend et charge les chaînes.',
],
'phone_code': ['Code on the TV', 'Code op de tv', 'Code auf dem Fernseher', 'Code sur le téléviseur'],
'phone_show': ['Show', 'Tonen', 'Anzeigen', 'Afficher'],
'phone_hide': ['Hide', 'Verbergen', 'Verbergen', 'Masquer'],
'phone_send': ['Send to the TV', 'Naar de tv sturen', 'An den Fernseher senden', 'Envoyer au téléviseur'],
'phone_send_again': ['Send again', 'Opnieuw sturen', 'Erneut senden', 'Renvoyer'],
'phone_sent': ['Sent to the TV…', 'Naar de tv gestuurd…', 'An den Fernseher gesendet…', 'Envoyé au téléviseur…'],
'phone_wrong_code': [
    'That code is not right. Type the code shown on the TV.',
    'Die code klopt niet. Typ de code die op de tv staat.',
    'Dieser Code stimmt nicht. Gib den Code vom Fernseher ein.',
    'Ce code n’est pas bon. Saisis le code affiché sur le téléviseur.',
],
'phone_locked': [
    'Too many wrong codes. In a minute the TV shows a new QR code; scan that one.',
    'Te vaak een verkeerde code. Over een minuut toont de tv een nieuwe QR-code; scan die.',
    'Zu oft ein falscher Code. In einer Minute zeigt der Fernseher einen neuen QR-Code; scanne diesen.',
    'Trop de codes erronés. Dans une minute, le téléviseur affiche un nouveau code QR ; scanne-le.',
],
'phone_offline': [
    'The TV cannot be reached. Is your phone on the same Wi-Fi as the TV?',
    'De tv is niet bereikbaar. Zit je telefoon op hetzelfde wifi-netwerk als de tv?',
    'Der Fernseher ist nicht erreichbar. Ist dein Handy im selben WLAN wie der Fernseher?',
    'Le téléviseur est injoignable. Ton téléphone est-il sur le même Wi-Fi que le téléviseur ?',
],
'phone_done_hint': ['You can put your phone away.', 'Je kunt je telefoon wegleggen.', 'Du kannst dein Handy weglegen.', 'Tu peux ranger ton téléphone.'],
# loading and result
'loading_title': ['Loading channels…', 'Zenders inladen…', 'Sender werden geladen…', 'Chargement des chaînes…'],
'loading_count': ['%1$s channels so far', '%1$s zenders tot nu toe', 'Bisher %1$s Sender', '%1$s chaînes pour l’instant'],
'loading_hint': ['Large lists can take a minute.', 'Grote lijsten kunnen een minuut duren.', 'Große Listen können eine Minute dauern.', 'Les grandes listes peuvent prendre une minute.'],
'ready_title': ['%1$s channels loaded', '%1$s zenders ingeladen', '%1$s Sender geladen', '%1$s chaînes chargées'],
'ready_groups': ['In %1$s groups', 'In %1$s groepen', 'In %1$s Gruppen', 'Dans %1$s groupes'],
'ready_guide_yes': ['TV guide found', 'Tv-gids gevonden', 'TV-Programm gefunden', 'Guide TV trouvé'],
'ready_guide_no': ['No TV guide in this list', 'Geen tv-gids in deze lijst', 'Kein TV-Programm in dieser Liste', 'Pas de guide TV dans cette liste'],
'ready_catchup': ['Catch-up on %1$s channels', 'Terugkijken op %1$s zenders', 'Replay bei %1$s Sendern', 'Replay sur %1$s chaînes'],
'ready_expires': ['Subscription valid until %1$s', 'Abonnement geldig tot %1$s', 'Abo gültig bis %1$s', 'Abonnement valable jusqu’au %1$s'],
'ready_updated': ['Updated %1$s', 'Bijgewerkt %1$s', 'Aktualisiert %1$s', 'Mis à jour %1$s'],
'channels_loading': ['Loading channels…', 'Zenders laden…', 'Sender werden geladen…', 'Chargement des chaînes…'],
'status_connecting': ['Connecting…', 'Verbinden…', 'Verbinden…', 'Connexion…'],
'status_reconnecting': ['Reconnecting…', 'Opnieuw verbinden…', 'Neu verbinden…', 'Reconnexion…'],
'status_failed': ['This channel is not playing right now; trying again', 'Deze zender speelt nu niet; we proberen het opnieuw', 'Dieser Sender läuft gerade nicht; neuer Versuch folgt', 'Cette chaîne ne passe pas ; nouvel essai en cours'],
'badge_catchup': ['CATCH-UP', 'TERUGKIJKEN', 'REPLAY', 'REPLAY'],
'group_favourites': ['Favourites', 'Favorieten', 'Favoriten', 'Favoris'],
'group_recent': ['Recent', 'Recent', 'Zuletzt', 'Récents'],
'favourite_add': ['Add to favourites', 'Toevoegen aan favorieten', 'Zu Favoriten hinzufügen', 'Ajouter aux favoris'],
'favourite_remove': ['Remove from favourites', 'Uit favorieten halen', 'Aus Favoriten entfernen', 'Retirer des favoris'],
'next_label': ['Next', 'Straks', 'Danach', 'Ensuite'],
'opt_sound': ['Sound', 'Geluid', 'Ton', 'Son'],
'opt_sound_sub': ['Language of the sound', 'Taal van het geluid', 'Sprache des Tons', 'Langue du son'],
'opt_subtitles': ['Subtitles', 'Ondertitels', 'Untertitel', 'Sous-titres'],
'opt_subtitles_sub': ['When the channel sends them', 'Als de zender ze meestuurt', 'Wenn der Sender sie mitsendet', 'Si la chaîne les envoie'],
'opt_favourite': ['Favourite', 'Favoriet', 'Favorit', 'Favori'],
'opt_favourite_sub': ['At the top of the channel list', 'Bovenaan in de zenderlijst', 'Oben in der Senderliste', 'En haut de la liste des chaînes'],
'opt_picture': ['Picture', 'Beeld', 'Bild', 'Image'],
'opt_picture_sub': ['Whole, filling or zoomed in', 'Passend, vullend of ingezoomd', 'Ganz, füllend oder gezoomt', 'Entière, remplie ou zoomée'],
'opt_info': ['Programme information', 'Programma-info', 'Sendungsinfo', 'Infos programme'],
'opt_info_sub': ['Also by holding OK', 'Ook met OK ingedrukt houden', 'Auch mit OK gedrückt halten', 'Aussi en maintenant OK'],
'yes_value': ['Yes', 'Ja', 'Ja', 'Oui'],
'no_value': ['No', 'Nee', 'Nein', 'Non'],
'picture_fit': ['Fit', 'Passend', 'Angepasst', 'Ajusté'],
'picture_fill': ['Fill', 'Vullend', 'Füllend', 'Rempli'],
'track_n': ['Track %1$s', 'Spoor %1$s', 'Spur %1$s', 'Piste %1$s'],
'info_none': ['No programme information for this channel', 'Geen programma-informatie voor deze zender', 'Keine Sendungsinfos für diesen Sender', 'Pas d’infos programme pour cette chaîne'],
'opt_from_start': ['From the start', 'Vanaf het begin', 'Von Anfang an', 'Depuis le début'],
'opt_from_start_sub': ['Began at %1$s', 'Begon om %1$s', 'Begann um %1$s', 'A commencé à %1$s'],
'catchup_days': ['Catch-up %1$d days', 'Terugkijken %1$d dagen', 'Replay %1$d Tage', 'Replay %1$d jours'],
'now_label': ['Now', 'Nu', 'Jetzt', 'Direct'],
'paused_label': ['Paused', 'Gepauzeerd', 'Pausiert', 'En pause'],
'day_today': ['Today', 'Vandaag', 'Heute', 'Aujourd’hui'],
'day_yesterday': ['Yesterday', 'Gisteren', 'Gestern', 'Hier'],
'day_tomorrow': ['Tomorrow', 'Morgen', 'Morgen', 'Demain'],
'archive_hint': ['OK pause  ·  ◀ ▶ %1$s  ·  Back to live', 'OK pauze  ·  ◀ ▶ %1$s  ·  Terug naar live', 'OK Pause  ·  ◀ ▶ %1$s  ·  Zurück zu live', 'OK pause  ·  ◀ ▶ %1$s  ·  Retour au direct'],
'skip_30s': ['30 seconds', '30 seconden', '30 Sekunden', '30 secondes'],
'skip_minute': ['1 minute', '1 minuut', '1 Minute', '1 minute'],
'updating': ['Updating…', 'Bijwerken…', 'Wird aktualisiert…', 'Mise à jour…'],
'refresh': ['Refresh', 'Bijwerken', 'Aktualisieren', 'Actualiser'],
'change': ['Change', 'Aanpassen', 'Ändern', 'Modifier'],
'remove': ['Remove', 'Verwijderen', 'Entfernen', 'Supprimer'],
# guide
'opt_guide': ['TV guide', 'Tv-gids', 'TV-Programm', 'Guide TV'],
'opt_guide_sub': ['Also with Back', 'Ook met Terug', 'Auch mit Zurück', 'Aussi avec Retour'],
'guide_to_now': ['To now', 'Naar nu', 'Zu jetzt', 'Maintenant'],
'guide_ended': ['Ended', 'Afgelopen', 'Vorbei', 'Terminé'],
'guide_later': ['Later', 'Straks', 'Später', 'Plus tard'],
'guide_ok_catchup': ['OK to watch back', 'OK om terug te kijken', 'OK zum Nachschauen', 'OK pour revoir'],
'guide_ok_watch': ['OK to watch', 'OK om te kijken', 'OK zum Ansehen', 'OK pour regarder'],
'guide_hint': ['CH +/− page · ▲ on the first row: day and group', 'CH +/− bladeren · ▲ op de eerste rij: dag en groep', 'CH +/− blättern · ▲ in der ersten Zeile: Tag und Gruppe', 'CH +/− pages · ▲ sur la première ligne : jour et groupe'],
'guide_loading': ['Loading the TV guide…', 'Tv-gids laden…', 'TV-Programm wird geladen…', 'Chargement du guide TV…'],
'guide_no_programmes': ['No programme information', 'Geen programma-informatie', 'Keine Sendungsinfos', 'Pas d’infos programme'],
# phone: organise channels page
'orgp_title': ['Organise channels', 'Zenders ordenen', 'Sender ordnen', 'Organiser les chaînes'],
'orgp_intro': [
    'Put your channels in your own order and groups. Press Save and the TV follows at once.',
    'Zet je zenders in je eigen volgorde en groepen. Druk op Opslaan en de tv neemt het meteen over.',
    'Bring deine Sender in deine eigene Reihenfolge und Gruppen. Tippe auf Speichern, und der Fernseher übernimmt es sofort.',
    'Range tes chaînes dans ton ordre et tes groupes. Appuie sur Enregistrer et le téléviseur suit aussitôt.',
],
'orgp_hint': [
    'Tap to select. Hold a channel to select everything up to it. Drag ≡ to move.',
    'Tik om te selecteren. Houd een zender vast om alles tot daar te selecteren. Sleep ≡ om te verplaatsen.',
    'Tippe zum Auswählen. Halte einen Sender gedrückt, um alles bis dorthin auszuwählen. Ziehe ≡ zum Verschieben.',
    'Touche pour sélectionner. Maintiens une chaîne pour tout sélectionner jusqu’à elle. Glisse ≡ pour déplacer.',
],
'orgp_search': ['Search', 'Zoeken', 'Suchen', 'Rechercher'],
'orgp_view': ['List', 'Lijst', 'Liste', 'Liste'],
'orgp_off_view': ['Switched off', 'Uitgezet', 'Ausgeschaltet', 'Désactivées'],
'orgp_own_groups': ['Your groups', 'Je eigen groepen', 'Deine Gruppen', 'Tes groupes'],
'orgp_provider_groups': ['Provider groups', 'Groepen van de aanbieder', 'Gruppen des Anbieters', 'Groupes du fournisseur'],
'orgp_range': ['Range', 'Reeks', 'Bereich', 'Plage'],
'orgp_range_start': ['Tap the first channel, then the last', 'Tik op de eerste zender en dan op de laatste', 'Tippe auf den ersten Sender, dann auf den letzten', 'Touche la première chaîne, puis la dernière'],
'orgp_range_end': ['Now tap the last channel', 'Tik nu op de laatste zender', 'Tippe jetzt auf den letzten Sender', 'Touche maintenant la dernière chaîne'],
'orgp_select_all': ['Select all', 'Alles selecteren', 'Alle auswählen', 'Tout sélectionner'],
'orgp_clear': ['Clear', 'Wissen', 'Aufheben', 'Désélectionner'],
'orgp_selected': ['%1$s selected', '%1$s geselecteerd', '%1$s ausgewählt', '%1$s sélectionnées'],
'orgp_move_top': ['Move to top', 'Naar boven', 'Nach oben', 'Placer en tête'],
'orgp_move_to': ['Move to…', 'Verplaatsen naar…', 'Verschieben nach…', 'Déplacer vers…'],
'orgp_position': ['New position', 'Nieuwe plek', 'Neue Position', 'Nouvelle position'],
'orgp_move': ['Move', 'Verplaatsen', 'Verschieben', 'Déplacer'],
'orgp_switch_off': ['Switch off', 'Uitzetten', 'Ausschalten', 'Désactiver'],
'orgp_switch_on': ['Switch on', 'Aanzetten', 'Einschalten', 'Activer'],
'orgp_to_group': ['To group…', 'Naar groep…', 'In Gruppe…', 'Vers un groupe…'],
'orgp_choose_group': ['Choose a group or make a new one', 'Kies een groep of maak een nieuwe', 'Wähle eine Gruppe oder lege eine neue an', 'Choisis un groupe ou crées-en un nouveau'],
'orgp_new_group': ['New group', 'Nieuwe groep', 'Neue Gruppe', 'Nouveau groupe'],
'orgp_add': ['Add', 'Toevoegen', 'Hinzufügen', 'Ajouter'],
'orgp_added': ['Added to %1$s', 'Toegevoegd aan %1$s', 'Zu %1$s hinzugefügt', 'Ajouté à %1$s'],
'orgp_remove_group': ['Remove from this group', 'Uit deze groep halen', 'Aus dieser Gruppe entfernen', 'Retirer de ce groupe'],
'orgp_rename': ['Rename', 'Naam wijzigen', 'Umbenennen', 'Renommer'],
'orgp_delete': ['Delete group', 'Groep verwijderen', 'Gruppe löschen', 'Supprimer le groupe'],
'orgp_deleted': ['Group deleted', 'Groep verwijderd', 'Gruppe gelöscht', 'Groupe supprimé'],
'orgp_group_name': ['Group name', 'Naam van de groep', 'Gruppenname', 'Nom du groupe'],
'orgp_done': ['Done', 'Klaar', 'Fertig', 'OK'],
'orgp_undo': ['Undo', 'Ongedaan maken', 'Rückgängig', 'Défaire'],
'orgp_save': ['Save', 'Opslaan', 'Speichern', 'Enregistrer'],
'orgp_saving': ['Saving…', 'Opslaan…', 'Wird gespeichert…', 'Enregistrement…'],
'orgp_saved': ['Saved. The TV is up to date.', 'Opgeslagen. De tv is bijgewerkt.', 'Gespeichert. Der Fernseher ist aktuell.', 'Enregistré. Le téléviseur est à jour.'],
'orgp_unsaved': ['Not saved yet', 'Nog niet opgeslagen', 'Noch nicht gespeichert', 'Pas encore enregistré'],
'orgp_empty': ['No channels here', 'Hier staan geen zenders', 'Hier sind keine Sender', 'Aucune chaîne ici'],
'orgp_off_tag': ['off', 'uit', 'aus', 'désactivée'],
'orgp_drag_off': [
    'Dragging works in All channels and your own groups, without a search.',
    'Slepen kan in Alle zenders en je eigen groepen, zonder zoekopdracht.',
    'Ziehen geht in Alle Sender und deinen eigenen Gruppen, ohne Suche.',
    'Le glisser marche dans Toutes les chaînes et tes groupes, sans recherche.',
],
'set_section_about': ['About', 'Over', 'Über', 'À propos'],
'org_your_groups': ['Your groups', 'Jouw groepen', 'Deine Gruppen', 'Tes groupes'],
'org_provider_groups': ['Provider’s groups', 'Groepen van je aanbieder', 'Gruppen deines Anbieters', 'Groupes du fournisseur'],
'org_selected_of': ['%1$s of %2$s selected', '%1$s van %2$s gekozen', '%1$s von %2$s gewählt', '%1$s sur %2$s choisies'],
'days_n': ['%1$d days', '%1$d dagen', '%1$d Tage', '%1$d jours'],
'in_min': ['in %1$d min', 'nog %1$d min', 'noch %1$d Min.', 'dans %1$d min'],
'in_hours_min': ['in %1$d h %2$d min', 'nog %1$d uur %2$d min', 'noch %1$d Std. %2$d Min.', 'dans %1$d h %2$d min'],
'hint_previous': ['Previous: %1$s', 'Vorige: %1$s', 'Vorher: %1$s', 'Précédente : %1$s'],
'hint_channels': ['Channels', 'Zenders', 'Sender', 'Chaînes'],
'hint_options': ['Options', 'Opties', 'Optionen', 'Options'],
'hint_watch': ['Watch', 'Kijken', 'Ansehen', 'Regarder'],
'hint_ok_long': ['OK hold', 'OK lang', 'OK halten', 'OK maintenu'],
'hint_menu_short': ['Menu', 'Menu', 'Menü', 'Menu'],
'hint_menu': ['Favourite, switch off, organise', 'Favoriet, uitzetten, ordenen', 'Favorit, ausblenden, ordnen', 'Favori, masquer, organiser'],
'key_back': ['Back', 'Terug', 'Zurück', 'Retour'],
'list_hint': ['◀ groups · ▶ programmes', '◀ groepen · ▶ programma’s', '◀ Gruppen · ▶ Sendungen', '◀ groupes · ▶ programmes'],
'sched_ended_ok': ['ended, OK to watch back', 'afgelopen, OK om terug te kijken', 'vorbei, OK zum Nachschauen', 'terminé, OK pour revoir'],
'opt_sound_tracks': ['%1$d tracks', '%1$d sporen', '%1$d Spuren', '%1$d pistes'],
'opt_sub_languages': ['%1$d languages', '%1$d talen beschikbaar', '%1$d Sprachen verfügbar', '%1$d langues disponibles'],
'opt_sub_one': ['On or off', 'Aan of uit', 'An oder aus', 'Activer ou non'],
'opt_sub_none': ['None on this channel', 'Niet bij deze zender', 'Nicht bei diesem Sender', 'Pas sur cette chaîne'],
'opt_fav_place': ['In your favourites at %1$d', 'In je favorieten op plek %1$d', 'In deinen Favoriten auf Platz %1$d', 'Dans tes favoris, place %1$d'],
'archive_pause': ['Pause', 'Pauze', 'Pause', 'Pause'],
'archive_play': ['Play', 'Verder', 'Weiter', 'Lecture'],
'archive_live': ['To live', 'Naar live', 'Zu live', 'Direct'],
'skip_30': ['30 s', '30 s', '30 s', '30 s'],
'skip_60': ['1 min', '1 min', '1 Min.', '1 min'],
'set_label_playing': ['Playing', 'Afspelen', 'Wiedergabe', 'Lecture'],
'set_label_sound': ['Sound and subtitles', 'Geluid en ondertitels', 'Ton und Untertitel', 'Son et sous-titres'],
'set_label_control': ['Remote and picture', 'Bediening en beeld', 'Bedienung und Bild', 'Télécommande et image'],
'set_buffer': ['Buffer', 'Buffer', 'Puffer', 'Tampon'],
'set_buffer_sub': ['Larger is steadier, zapping a little slower', 'Ruimer is stabieler, zappen iets trager', 'Größer ist stabiler, Umschalten langsamer', 'Plus grand est plus stable, zapping plus lent'],
'buffer_normal': ['Normal', 'Normaal', 'Normal', 'Normal'],
'buffer_large': ['Large', 'Ruim', 'Groß', 'Grand'],
'set_tunnel': ['Tunnelled playback', 'Getunneld afspelen', 'Getunnelte Wiedergabe', 'Lecture tunnelisée'],
'set_tunnel_sub': ['Only turn on when the picture judders', 'Alleen aanzetten als het beeld schokt', 'Nur einschalten, wenn das Bild ruckelt', 'Seulement si l’image saccade'],
'on_value': ['On', 'Aan', 'An', 'Oui'],
'set_sound_lang': ['Preferred sound language', 'Voorkeurstaal geluid', 'Bevorzugte Tonsprache', 'Langue audio préférée'],
'set_sound_lang_sub': ['When a channel has more tracks', 'Als een zender meer sporen heeft', 'Wenn ein Sender mehrere Spuren hat', 'Si une chaîne a plusieurs pistes'],
'set_sub_lang': ['Preferred subtitles', 'Voorkeur ondertitels', 'Bevorzugte Untertitel', 'Sous-titres préférés'],
'set_sub_lang_sub': ['When the channel sends them', 'Als de zender ze meestuurt', 'Wenn der Sender sie mitsendet', 'Si la chaîne les envoie'],
'pref_none': ['No preference', 'Geen voorkeur', 'Keine Vorliebe', 'Aucune préférence'],
'org_choose_countries': ['Choose countries…', 'Landen kiezen…', 'Länder wählen…', 'Choisir les pays…'],
'org_add_group': ['+ New group', '+ Nieuwe groep', '+ Neue Gruppe', '+ Nouveau groupe'],
'org_filter_label': ['Channel name contains', 'Zendernaam bevat', 'Sendername enthält', 'Le nom de la chaîne contient'],
'org_hint_choose': ['Choose', 'Kiezen', 'Wählen', 'Choisir'],
'org_hint_actions': ['above the list: search and actions', 'boven de lijst: zoeken en acties', 'über der Liste: Suche und Aktionen', 'au-dessus de la liste : recherche et actions'],
'org_hint_phone_key': ['Phone', 'Telefoon', 'Handy', 'Téléphone'],
'org_hint_phone': ['QR code on the left', 'QR-code links', 'QR-Code links', 'code QR à gauche'],
# updates
'upd_title': ['Updates', 'Updates', 'Updates', 'Mises à jour'],
'upd_check': ['Check', 'Controleren', 'Prüfen', 'Vérifier'],
'upd_install': ['Install', 'Installeren', 'Installieren', 'Installer'],
'upd_not_yet': ['Comes with the first public version', 'Komt met de eerste openbare versie', 'Kommt mit der ersten öffentlichen Version', 'Avec la première version publique'],
'upd_checking': ['Checking…', 'Controleren…', 'Wird geprüft…', 'Vérification…'],
'upd_downloading': ['Downloading… %1$d%%', 'Downloaden… %1$d%%', 'Herunterladen… %1$d%%', 'Téléchargement… %1$d%%'],
'upd_installing': ['Installing…', 'Installeren…', 'Wird installiert…', 'Installation…'],
'upd_available': ['Version %1$s is ready', 'Versie %1$s staat klaar', 'Version %1$s ist bereit', 'Version %1$s disponible'],
'upd_current': ['Up to date (checked %1$s)', 'Bijgewerkt (gecontroleerd %1$s)', 'Aktuell (geprüft %1$s)', 'À jour (vérifié %1$s)'],
'upd_never': ['Not checked yet', 'Nog niet gecontroleerd', 'Noch nicht geprüft', 'Pas encore vérifié'],
'upd_offline': ['No connection to the update server', 'Geen verbinding met de updateserver', 'Keine Verbindung zum Update-Server', 'Pas de connexion au serveur'],
'upd_corrupt': ['The download was damaged; try again', 'De download was beschadigd; probeer opnieuw', 'Download beschädigt; bitte erneut', 'Téléchargement abîmé ; réessaie'],
'upd_foreign': ['This file is not from MyTV Live', 'Dit bestand komt niet van MyTV Live', 'Diese Datei ist nicht von MyTV Live', 'Ce fichier ne vient pas de MyTV Live'],
'upd_permission': ['Allow MyTV Live to install, then press Back', 'Sta MyTV Live toe te installeren en druk op Terug', 'MyTV Live das Installieren erlauben, dann Zurück', 'Autorise MyTV Live à installer, puis Retour'],
'upd_silent': ['Install new versions', 'Installeren nieuwe versies', 'Neue Versionen installieren', 'Installer les nouvelles versions'],
'upd_silent_sub': ['New versions are installed at once', 'Nieuwe versies worden direct geïnstalleerd', 'Neue Versionen werden sofort installiert', 'Les nouvelles versions s’installent directement'],
'upd_silent_asking': ['Choose "Always allow" on the TV', 'Kies "Altijd toestaan" op de tv', 'Wähle „Immer zulassen“ am TV', 'Choisis « Toujours autoriser »'],
'upd_cancelled': ['Not installed', 'Niet geïnstalleerd', 'Nicht installiert', 'Non installé'],
'upd_no_space': ['Not enough space on the TV', 'Te weinig ruimte op de tv', 'Zu wenig Speicher auf dem Fernseher', 'Pas assez de place sur le téléviseur'],
'upd_failed': ['Installing did not work', 'Installeren lukte niet', 'Installation fehlgeschlagen', 'L’installation a échoué'],
'upd_weekly': ['Check every week', 'Elke week controleren', 'Jede Woche prüfen', 'Vérifier chaque semaine'],
'upd_weekly_sub': ['Only asks GitHub for the newest version', 'Vraagt alleen GitHub naar de nieuwste versie', 'Fragt nur GitHub nach der neuesten Version', 'Demande seulement la dernière version à GitHub'],
'edit_done': ['Done', 'Klaar', 'Fertig', 'Terminé'],
'set_section_channels': ['Channels', 'Zenders', 'Sender', 'Chaînes'],
'set_section_system': ['System', 'Systeem', 'System', 'Système'],
'set_refresh_all': ['Refresh channels and guide', 'Zenders en tv-gids bijwerken', 'Sender und Programm aktualisieren', 'Actualiser chaînes et guide'],
'refresh_times': ['Automatic every day · last done %1$s', 'Gaat elke dag vanzelf · laatst bijgewerkt %1$s', 'Täglich automatisch · zuletzt %1$s', 'Chaque jour automatiquement · dernière fois %1$s'],
'zap_lower': ['▲ previous · ▼ next', '▲ vorige · ▼ volgende', '▲ vorheriger · ▼ nächster', '▲ précédente · ▼ suivante'],
'zap_higher': ['▲ next · ▼ previous', '▲ volgende · ▼ vorige', '▲ nächster · ▼ vorheriger', '▲ suivante · ▼ précédente'],
'picture_zoom': ['Zoom', 'Ingezoomd', 'Gezoomt', 'Zoom'],
'hint_info': ['Info', 'Info', 'Info', 'Infos'],
'card_live': ['Live', 'Live', 'Live', 'En direct'],
'hint_watch_back': ['Watch back', 'Terugkijken', 'Nachschauen', 'Revoir'],
'key_menu': ['Menu', 'Menu', 'Menü', 'Menu'],
'guide_menu_hint': ['Day and group', 'Dag en groep', 'Tag und Gruppe', 'Jour et groupe'],
'catchup_back_days': ['Watch back up to %1$d days', 'Tot %1$d dagen terug te kijken', 'Bis %1$d Tage nachschauen', 'Revoir jusqu’à %1$d jours'],
'guide_up_hint': ['at the top: buttons', 'bovenaan: knoppen', 'oben: Tasten', 'en haut : boutons'],
'guide_pick_day': ['Day', 'Dag', 'Tag', 'Jour'],
'guide_pick_group': ['Group', 'Groep', 'Gruppe', 'Groupe'],
'about_version': ['Version %1$s', 'Versie %1$s', 'Version %1$s', 'Version %1$s'],
'about_what': [
    'MyTV Live plays the IPTV subscription you enter yourself. The app contains no channels and sells none; they come from your own provider.',
    'MyTV Live speelt het IPTV-abonnement af dat je zelf invoert. Er zitten geen zenders in de app en de app verkoopt er geen; ze komen van je eigen aanbieder.',
    'MyTV Live spielt das IPTV-Abo ab, das du selbst eingibst. Die App enthält keine Sender und verkauft keine; sie kommen von deinem eigenen Anbieter.',
    'MyTV Live lit l’abonnement IPTV que tu saisis toi-même. L’appli ne contient ni ne vend aucune chaîne ; elles viennent de ton propre fournisseur.',
],
'about_built_title': ['Built with', 'Gemaakt met', 'Erstellt mit', 'Réalisé avec'],
'valid_until': ['valid until %1$s', 'geldig tot %1$s', 'gültig bis %1$s', 'valable jusqu’au %1$s'],
'about_know': ['Good to know', 'Goed om te weten', 'Gut zu wissen', 'Bon à savoir'],
'about_private': ['Private', 'Privé', 'Privat', 'Privé'],
'about_private_line': ['No account, no advertising, no tracking', 'Geen account, geen reclame, geen tracking', 'Kein Konto, keine Werbung, kein Tracking', 'Sans compte, sans publicité, sans pistage'],
'about_login': ['Your login', 'Je inloggegevens', 'Deine Zugangsdaten', 'Tes identifiants'],
'about_login_line': ['Encrypted on this TV; only sent to your provider', 'Versleuteld op deze tv; alleen naar je aanbieder', 'Verschlüsselt auf diesem Fernseher; nur an deinen Anbieter', 'Chiffrés sur ce téléviseur ; envoyés à ton seul fournisseur'],
'credit_playing': ['Playing', 'Afspelen', 'Wiedergabe', 'Lecture'],
'credit_screens': ['Screens', 'Schermen', 'Oberfläche', 'Écrans'],
'credit_qr': ['QR codes', 'QR-codes', 'QR-Codes', 'Codes QR'],
'save': ['Save', 'Bewaren', 'Speichern', 'Enregistrer'],
'live_ask_title': ['Back to live TV?', 'Terug naar live tv?', 'Zurück zu Live-TV?', 'Revenir au direct ?'],
'live_ask_text': ['You are watching back: %1$s', 'Je kijkt nu terug: %1$s', 'Du schaust gerade nach: %1$s', 'Tu regardes en replay : %1$s'],
'live_ask_stay': ['Keep watching back', 'Verder terugkijken', 'Weiter nachschauen', 'Continuer le replay'],
'upd_view': ['View', 'Bekijken', 'Ansehen', 'Voir'],
'upd_later': ['Later', 'Later', 'Später', 'Plus tard'],
'upd_you_have': ['You have version %1$s', 'Je hebt versie %1$s', 'Du hast Version %1$s', 'Tu as la version %1$s'],
'tag_new': ['New', 'Nieuw', 'Neu', 'Nouveau'],
'tag_improved': ['Improved', 'Verbeterd', 'Verbessert', 'Amélioré'],
'tag_fixed': ['Fixed', 'Opgelost', 'Behoben', 'Corrigé'],
'tag_security': ['Security', 'Beveiliging', 'Sicherheit', 'Sécurité'],
'upd_updated': ['Updated to version %1$s', 'Bijgewerkt naar versie %1$s', 'Aktualisiert auf Version %1$s', 'Mis à jour vers la version %1$s'],
# search
'search_title': ['Search', 'Zoeken', 'Suchen', 'Rechercher'],
'search_field': ['Channel or programme', 'Zender of programma', 'Sender oder Sendung', 'Chaîne ou programme'],
'search_hint': ['Press OK to type', 'Druk op OK om te typen', 'OK drücken zum Tippen', 'Appuie sur OK pour écrire'],
'search_channels': ['Channels', 'Zenders', 'Sender', 'Chaînes'],
'search_programmes': ['Programmes', 'Programma’s', 'Sendungen', 'Programmes'],
'search_none': ['Nothing found', 'Niets gevonden', 'Nichts gefunden', 'Rien trouvé'],
'search_busy': ['Searching…', 'Zoeken…', 'Suche…', 'Recherche…'],
# organising
'org_title': ['Organise channels', 'Zenders ordenen', 'Sender ordnen', 'Organiser les chaînes'],
'org_sub': ['Order, switch off, own groups', 'Volgorde, uitzetten, eigen groepen', 'Reihenfolge, ausblenden, eigene Gruppen', 'Ordre, masquer, groupes à toi'],
'org_off_group': ['Switched off', 'Uitgezet', 'Ausgeblendet', 'Masquées'],
'org_move': ['Move', 'Verplaatsen', 'Verschieben', 'Déplacer'],
'org_to_group': ['To group…', 'Naar groep…', 'In Gruppe…', 'Dans un groupe…'],
'org_switch_off': ['Switch off', 'Uitzetten', 'Ausblenden', 'Masquer'],
'org_switch_on': ['Switch on', 'Aanzetten', 'Einblenden', 'Afficher'],
'org_out_of_group': ['Out of group', 'Uit groep', 'Aus der Gruppe', 'Retirer du groupe'],
'org_select_all': ['Select all', 'Alles kiezen', 'Alle wählen', 'Tout choisir'],
'org_clear': ['Clear', 'Wissen', 'Leeren', 'Effacer'],
'org_selected': ['%1$s selected', '%1$s gekozen', '%1$s gewählt', '%1$s choisies'],
'org_count': ['%1$s channels', '%1$s zenders', '%1$s Sender', '%1$s chaînes'],
'org_hint': ['OK choose · hold OK: all · ◀ groups · ▲ actions', 'OK kiezen · OK vasthouden: alles · ◀ groepen · ▲ acties', 'OK wählen · OK halten: alle · ◀ Gruppen · ▲ Aktionen', 'OK choisir · OK maintenu : tout · ◀ groupes · ▲ actions'],
'org_move_hint': ['▲▼ move · CH +/− page · digits: to a place · OK put down · Back cancel', '▲▼ verplaatsen · CH +/− pagina · cijfers: naar plek · OK neerzetten · Terug annuleren', '▲▼ verschieben · CH +/− Seite · Ziffern: zu Platz · OK ablegen · Zurück abbrechen', '▲▼ déplacer · CH +/− page · chiffres : vers une place · OK poser · Retour annuler'],
'org_new_group': ['New group…', 'Nieuwe groep…', 'Neue Gruppe…', 'Nouveau groupe…'],
'org_group_name': ['Name of the group', 'Naam van de groep', 'Name der Gruppe', 'Nom du groupe'],
'org_group_hint': ['e.g. Sport', 'bijv. Sport', 'z. B. Sport', 'p. ex. Sport'],
'org_make': ['Make', 'Maken', 'Anlegen', 'Créer'],
'org_phone_title': ['Or on your phone', 'Of op je telefoon', 'Oder am Handy', 'Ou sur ton téléphone'],
'org_phone_text': ['Drag and select ranges', 'Slepen en reeksen kiezen', 'Ziehen und Bereiche wählen', 'Glisser, choisir des plages'],
'org_empty': ['No channels here', 'Geen zenders hier', 'Keine Sender hier', 'Aucune chaîne ici'],
# settings
'opt_settings': ['Settings', 'Instellingen', 'Einstellungen', 'Paramètres'],
'opt_settings_sub': ['Subscription, quality, language and more', 'Abonnement, kwaliteit, taal en meer', 'Abo, Qualität, Sprache und mehr', 'Abonnement, qualité, langue et plus'],
'set_section_watch': ['Watching', 'Kijken', 'Fernsehen', 'Regarder'],
'set_section_guide': ['TV guide', 'Tv-gids', 'TV-Programm', 'Guide TV'],
'set_section_app': ['App', 'App', 'App', 'Appli'],
'set_refresh': ['Refresh subscription', 'Abonnement bijwerken', 'Abo aktualisieren', 'Actualiser l’abonnement'],
'set_change': ['Change subscription', 'Abonnement aanpassen', 'Abo ändern', 'Modifier l’abonnement'],
'set_change_sub': ['Server, user name or password', 'Server, gebruikersnaam of wachtwoord', 'Server, Benutzername oder Passwort', 'Serveur, identifiant ou mot de passe'],
'set_countries_sub': ['Which channels the list shows', 'Welke zenders de lijst toont', 'Welche Sender die Liste zeigt', 'Quelles chaînes la liste affiche'],
'set_remove': ['Remove subscription', 'Abonnement verwijderen', 'Abo entfernen', 'Supprimer l’abonnement'],
'set_remove_sub': ['Asks you to confirm first', 'Vraagt eerst om bevestiging', 'Fragt vorher nach', 'Demande d’abord confirmation'],
'set_remove_ask': ['Remove %1$s from this TV?', '%1$s van deze tv verwijderen?', '%1$s von diesem Fernseher entfernen?', 'Supprimer %1$s de ce téléviseur ?'],
'set_remove_text': [
    'The channels and the guide disappear from this TV. Your subscription with the provider stays as it is.',
    'De zenders en de gids verdwijnen van deze tv. Je abonnement bij de aanbieder blijft gewoon bestaan.',
    'Sender und Programm verschwinden von diesem Fernseher. Dein Abo beim Anbieter bleibt bestehen.',
    'Les chaînes et le guide disparaissent de ce téléviseur. Ton abonnement chez le fournisseur reste inchangé.',
],
'cancel': ['Cancel', 'Annuleren', 'Abbrechen', 'Annuler'],
'set_quality': ['Quality', 'Kwaliteit', 'Qualität', 'Qualité'],
'set_quality_sub': ['Which version of a channel plays first', 'Welke versie van een zender eerst speelt', 'Welche Version eines Senders zuerst läuft', 'Quelle version d’une chaîne passe d’abord'],
'quality_high': ['Full HD', 'Full HD', 'Full HD', 'Full HD'],
'quality_best': ['Best (4K)', 'Beste (4K)', 'Beste (4K)', 'Meilleure (4K)'],
'quality_light': ['Light (HD)', 'Licht (HD)', 'Leicht (HD)', 'Légère (HD)'],
'quality_high_sub': ['Sharp, and fine on most connections', 'Scherp, en goed op de meeste verbindingen', 'Scharf und für die meisten Anschlüsse gut', 'Net, et bien pour la plupart des connexions'],
'quality_best_sub': ['4K where the channel has it; needs fast internet', '4K waar de zender dat heeft; vraagt snel internet', '4K, wo vorhanden; braucht schnelles Internet', '4K si la chaîne l’a ; demande un Internet rapide'],
'quality_light_sub': ['For a slow or busy connection', 'Voor een trage of drukke verbinding', 'Für eine langsame oder volle Leitung', 'Pour une connexion lente ou chargée'],
'set_zap': ['Zapping with the arrows', 'Zappen met de pijltjes', 'Umschalten mit den Pfeilen', 'Zapper avec les flèches'],
'set_zap_sub': ['Which way ▲ and ▼ go through the channels', 'Welke kant ▲ en ▼ op gaan door de zenders', 'In welche Richtung ▲ und ▼ umschalten', 'Dans quel sens ▲ et ▼ zappent'],
'set_guide': ['Refresh TV guide', 'Tv-gids bijwerken', 'TV-Programm aktualisieren', 'Actualiser le guide TV'],
'set_language_sub': ['Menus and texts of the app', 'Menu’s en teksten van de app', 'Menüs und Texte der App', 'Menus et textes de l’appli'],
'set_about': ['About MyTV Live', 'Over MyTV Live', 'Über MyTV Live', 'À propos de MyTV Live'],
'set_about_sub': ['Version %1$s · what the app does and keeps', 'Versie %1$s · wat de app doet en bewaart', 'Version %1$s · was die App tut und speichert', 'Version %1$s · ce que fait et garde l’appli'],
# loading failed
'err_title': ['Could not load the channels', 'De zenders konden niet worden ingeladen', 'Die Sender konnten nicht geladen werden', 'Impossible de charger les chaînes'],
'err_no_connection': [
    'The server cannot be reached. Check the address and the TV’s internet connection.',
    'De server is niet bereikbaar. Controleer het adres en de internetverbinding van de tv.',
    'Der Server ist nicht erreichbar. Prüfe die Adresse und die Internetverbindung des Fernsehers.',
    'Le serveur est injoignable. Vérifie l’adresse et la connexion Internet du téléviseur.',
],
'err_not_found': [
    'The server answers, but this address does not exist there. Check the address.',
    'De server antwoordt, maar dit adres bestaat daar niet. Controleer het adres.',
    'Der Server antwortet, aber diese Adresse gibt es dort nicht. Prüfe die Adresse.',
    'Le serveur répond, mais cette adresse n’y existe pas. Vérifie l’adresse.',
],
'err_login': [
    'The user name or password is not accepted.',
    'De gebruikersnaam of het wachtwoord wordt niet geaccepteerd.',
    'Benutzername oder Passwort werden nicht akzeptiert.',
    'Le nom d’utilisateur ou le mot de passe n’est pas accepté.',
],
'err_expired': [
    'This subscription has expired. Renew it with your provider.',
    'Dit abonnement is verlopen. Verleng het bij je aanbieder.',
    'Dieses Abo ist abgelaufen. Verlängere es bei deinem Anbieter.',
    'Cet abonnement a expiré. Renouvelle-le auprès de ton fournisseur.',
],
'err_not_playlist': [
    'This address does not give a channel list. Check that it is the M3U link from your provider.',
    'Dit adres geeft geen zenderlijst. Controleer of het de M3U-link van je aanbieder is.',
    'Diese Adresse liefert keine Senderliste. Prüfe, ob es der M3U-Link deines Anbieters ist.',
    'Cette adresse ne donne pas de liste de chaînes. Vérifie qu’il s’agit du lien M3U de ton fournisseur.',
],
'err_empty': [
    'The list is empty: there are no live channels in it.',
    'De lijst is leeg: er staan geen live-zenders in.',
    'Die Liste ist leer: Sie enthält keine Live-Sender.',
    'La liste est vide : elle ne contient aucune chaîne en direct.',
],
}
ARR = {}

# Android resource folders for language tags (Android still uses old codes for Indonesian and Hebrew).
QUALIFIER = {'en': '', 'id': 'in', 'he': 'iw', 'pt-BR': 'pt-rBR', 'zh-CN': 'zh-rCN', 'zh-TW': 'zh-rTW'}
EXTRA = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'strings')


def esc(v):
    v = v.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;').replace("'", "\\'").replace('"', '\\"')
    if v.startswith('@') or v.startswith('?'):
        v = '\\' + v
    return v


def placeholders(v):
    return sorted(re.findall(r'%\d+\$[sd]|%\d+\$\.\d+f|%[sd]', v))


def languages():
    """(tag, {key: text}, {array: [items]}) for every language: the table's languages, then the JSON files."""
    problems = []
    for k, vals in S.items():
        if len(vals) != len(L):
            problems.append(f'{k}: {len(vals)} texts, expected {len(L)}')
        elif any(placeholders(v) != placeholders(vals[0]) for v in vals):
            problems.append(f'{k}: placeholders differ between languages')
    if problems:
        sys.exit('\n'.join(problems))
    for i, lang in enumerate(L):
        yield lang, {k: v[i] for k, v in S.items()}, {k: v[i] for k, v in ARR.items()}
    for f in sorted(os.listdir(EXTRA)) if os.path.isdir(EXTRA) else []:
        if not f.endswith('.json'):
            continue
        t = json.load(open(os.path.join(EXTRA, f), encoding='utf-8'))
        tag, got, arr = t['_tag'], t['strings'], t.get('arrays', {})
        assert f == tag + '.json', f
        problems += [f'{tag}: missing {k}' for k in S if k not in got] + [f'{tag}: unknown {k}' for k in got if k not in S]
        problems += [f'{tag}: placeholders of {k}' for k in S if k in got and placeholders(got[k]) != placeholders(S[k][0])]
        problems += [f'{tag}: array {k}' for k in ARR if len(arr.get(k, [])) != len(ARR[k][0])]
        yield tag, got, arr
    if problems:
        sys.exit('\n'.join(problems))


if __name__ == '__main__':
    all_langs = list(languages())
    for lang, texts, arrays in all_langs:
        q = QUALIFIER.get(lang, lang)
        d = os.path.join(RES, 'values' + ('-' + q if q else ''))
        os.makedirs(d, exist_ok=True)
        out = ['<?xml version="1.0" encoding="utf-8"?>',
               '<!-- Generated by tools/strings.py (all languages share the same keys): change texts there. -->',
               '<resources>']
        for k in S:
            v = texts[k]
            fmt = ' formatted="false"' if ('%' in v and '%1$' not in v) else ''
            out.append(f'    <string name="{k}"{fmt}>{esc(v)}</string>')
        for k in ARR:
            out.append(f'    <string-array name="{k}">' + ''.join(f'<item>{esc(x)}</item>' for x in arrays[k]) + '</string-array>')
        out.append('</resources>')
        with open(os.path.join(d, 'strings.xml'), 'w', encoding='utf-8', newline='\n') as fh:
            fh.write('\n'.join(out) + '\n')
    print('keys', len(S), 'languages', len(all_langs))
