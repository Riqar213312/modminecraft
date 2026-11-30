AUTSELL - Minecraft 1.21.11 / Fabric

WYMAGANIA
- Minecraft Java Edition 1.21.11
- Fabric Loader 0.18.1 lub nowszy zgodny z 1.21.11
- Fabric API 0.141.1+1.21.11
- Java JDK 21
- Gradle 9.2+ (wymagany przez Loom 1.14)

BUDOWANIE
1. Rozpakuj ZIP.
2. Otwórz folder AutoSell_Fabric_1.21.11 w VS Code lub IntelliJ IDEA.
3. Upewnij się, że Gradle używa JDK 21.
4. W terminalu w katalogu projektu uruchom:
   gradle build
5. Gotowy, remapowany mod powinien powstać w:
   build/libs/
   Wybierz autosell-1.0.0.jar (bez "-dev").

INSTALACJA
- Zainstaluj Fabric Loader dla Minecraft 1.21.11.
- Zainstaluj Fabric API dla Minecraft 1.21.11.
- Skopiuj autosell-1.0.0.jar do .minecraft/mods.
- Uruchom grę na profilu Fabric.

KOMENDY W GRZE
/sellanie ustaw  - trzymaj niebieskie jajko w głównej ręce i wpisz komendę.
/sellanie ON     - włącza automat.
/sellanie OFF    - wyłącza automat.

WAŻNE O GUI
Ten projekt zakłada standardowy GenericContainerScreen z dokładnie 5 rzędami.
Sloty GUI: 0-44. Sloty ekwipunku gracza zaczynają się od 45.
Kod celowo NIE klika papieru tylko dlatego, że jest papierem. Szuka papieru,
którego nazwa zawiera: sprzed, sell, zatwier, confirm, akcept, zielon lub green.
Jeśli przycisk na serwerze ma inną nazwę albo jest bez nazwy, automat przerwie
operację zamiast kliknąć przypadkowy przedmiot.

Nie otrzymałem zrzutu ekranu GUI /sell, więc nie da się potwierdzić
dokładnego slotu przycisku ani tego, czy serwerowy GUI pozwala na QUICK_MOVE.
Przed użyciem na serwerze sprawdź działanie ostrożnie i doślij screenshot GUI,
jeśli papier nie zostanie rozpoznany.

DODATKOWE UWAGI
- /sellanie ustaw wybiera typ przedmiotu (Item), nie konkretny wariant NBT.
  Jeśli serwer używa różnych custom itemów na bazie tego samego typu, może
  być potrzebne dopasowanie po komponentach/NBT.
- Automat jest klientowy. Serwer może blokować automatyczne przenoszenie
  przedmiotów lub klikanie GUI.
- W tym ZIP-ie znajduje się projekt źródłowy, nie gotowy JAR. JAR buduje się
  lokalnie poleceniem Gradle build.
