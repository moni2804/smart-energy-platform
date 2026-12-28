package ro.tuc.ds.support;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/**
 * Rule-based customer support: keyword matching, first matching rule wins.
 * Messages that match no rule are answered by {@link AiAssistant}.
 */
@Component
public class RuleEngine {

    record Rule(String name, List<String> keywords, String answer) { }

    private final List<Rule> rules = List.of(
            new Rule("greeting", List.of("hello", "hi", "hey", "salut", "buna", "neata"),
                    "Bună! Sunt asistentul EMS. Te pot ajuta cu dispozitive, consum, alerte sau contul tău."),
            new Rule("password", List.of("parola", "password", "forgot", "uitat", "reset"),
                    "Parola nu poate fi resetată din aplicație. Scrie-i administratorului și îți va seta o parolă nouă."),
            new Rule("login", List.of("login", "autentific", "sign in", "conectez", "logare"),
                    "Pentru autentificare folosește numele de utilizator și parola primite de la administrator."),
            new Rule("devices", List.of("device", "dispozitiv", "aparat", "smart meter", "contor"),
                    "Dispozitivele asociate contului tău apar în secțiunea My devices, cu consumul maxim pentru fiecare."),
            new Rule("alerts", List.of("alert", "overconsumption", "depasire", "supraconsum", "avertizare"),
                    "Primești o alertă în timp real când consumul unui dispozitiv într-o oră depășește consumul maxim setat."),
            new Rule("history", List.of("history", "istoric", "grafic", "chart", "zi trecuta"),
                    "În Historical energy consumption alegi o zi (și opțional un dispozitiv) și vezi consumul pe ore, în kWh."),
            new Rule("consumption", List.of("consumption", "consum", "kwh", "energie", "energy"),
                    "Consumul este măsurat la 10 minute și agregat pe ore. Îl vezi în graficul de consum al zilei selectate."),
            new Rule("assign", List.of("assign", "asoci", "aloc", "adauga dispozitiv", "add device"),
                    "Asocierea unui dispozitiv cu un cont se face doar de către administrator. Scrie-i aici ce dispozitiv dorești."),
            new Rule("maxConsumption", List.of("maxim", "limit", "prag", "threshold"),
                    "Consumul maxim orar al unui dispozitiv este setat de administrator și apare în lista My devices."),
            new Rule("account", List.of("cont", "account", "profil", "username", "utilizator"),
                    "Datele contului (nume, utilizator, rol) sunt gestionate de administrator. Pentru modificări, scrie-i aici."),
            new Rule("price", List.of("price", "pret", "cost", "factura", "tarif"),
                    "EMS monitorizează doar consumul. Pentru cost, înmulțește kWh din grafic cu tariful furnizorului tău."),
            new Rule("notifications", List.of("notific", "websocket", "nu primesc", "real time", "timp real"),
                    "Notificările vin prin conexiunea WebSocket cât timp ești autentificat. Dacă nu apar, reîncarcă pagina."),
            new Rule("human", List.of("admin", "operator", "om", "human", "persoana"),
                    "Mesajele tale sunt văzute și de administrator, care îți poate răspunde direct în acest chat."),
            new Rule("thanks", List.of("multumesc", "mersi", "thank", "thx"),
                    "Cu plăcere! Dacă mai ai întrebări, scrie aici oricând."),
            new Rule("bye", List.of("bye", "pa", "la revedere", "o zi buna"),
                    "La revedere! O zi bună!"));

    public Optional<String> answer(String rawMessage) {
        String message = normalize(rawMessage);
        Set<String> tokens = Arrays.stream(message.split("[^\\p{L}\\p{N}]+")).collect(Collectors.toSet());
        return rules.stream()
                .filter(rule -> rule.keywords().stream().anyMatch(k -> matches(message, tokens, k)))
                .map(Rule::answer)
                .findFirst();
    }

    public int size() {
        return rules.size();
    }

    /** Short keywords (and multi-word phrases) are matched as whole words/phrases, longer ones as prefixes. */
    private static boolean matches(String message, Set<String> tokens, String keyword) {
        if (keyword.contains(" ")) {
            return (" " + message + " ").contains(" " + keyword + " ");
        }
        if (keyword.length() <= 3) {
            return tokens.contains(keyword);
        }
        return tokens.stream().anyMatch(t -> t.startsWith(keyword));
    }

    /** Lower case, without Romanian diacritics, single spaces. */
    static String normalize(String text) {
        String noDiacritics = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noDiacritics.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
}
