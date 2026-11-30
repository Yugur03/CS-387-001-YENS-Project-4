import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public class LevelStatisticalReporter {
    private static final Path LEVEL_DIRECTORY = Paths.get("levels/YENS");
    private static final Path OUTPUT_FILE = Paths.get("levels/YENS/level_statistical_report.csv");

    private static int levelNumber(Path path) {
        String name = path.getFileName().toString();

        return Integer.parseInt(name.substring(4, name.length() - 4));
    }

    public static void main(String[] args) throws IOException {
        List<Path> levels = new ArrayList<>();

        try (Stream<Path> files = Files.list(LEVEL_DIRECTORY)) {
            files.filter(path -> path.getFileName().toString().matches("lvl-\\d+\\.txt"))
                    .sorted((a, b) -> Integer.compare(
                            levelNumber(a),
                            levelNumber(b)))
                    .forEach(levels::add);
        }

        if (levels.isEmpty()) {
            System.out.println("No level files found in " + LEVEL_DIRECTORY);
            return;
        }

        List<String> csv = new ArrayList<>();
        csv.add("level,M,F,y,Y,E/g,G,k,K,r,R,X,#,%,|,*,b,B,?/@,Q/!,1,2,D,S,C,U,L,o,t,T,<,>,[,]");

        for (Path path : levels) {
            String filename = path.getFileName().toString();
            String level = Files.readString(path, StandardCharsets.UTF_8);

            int M = 0;
            int F = 0;
            int y = 0;
            int Y = 0;
            int E_g = 0;
            int G = 0;
            int k = 0;
            int K = 0;
            int r = 0;
            int R = 0;
            int X = 0;
            int hashtag = 0;
            int percent = 0;
            int verticalBar = 0;
            int star = 0;
            int b = 0;
            int B = 0;
            int question_at = 0;
            int Q_exclamation = 0;
            int one = 0;
            int two = 0;
            int D = 0;
            int S = 0;
            int C = 0;
            int U = 0;
            int L = 0;
            int o = 0;
            int t = 0;
            int T = 0;
            int leftAngle = 0;
            int rightAngle = 0;
            int leftSquareBracket = 0;
            int rightSquareBracket = 0;

            // Count occurrences of each tile/sprite symbol on each level file
            for (char c : level.toCharArray()) {
                switch (c) {
                    case 'M': M++; break;
                    case 'F': F++; break;
                    case 'y': y++; break;
                    case 'Y': Y++; break;
                    case 'E':
                    case 'g': E_g++; break;
                    case 'G': G++; break;
                    case 'k': k++; break;
                    case 'K': K++; break;
                    case 'r': r++; break;
                    case 'R': R++; break;
                    case 'X': X++; break;
                    case '#': hashtag++; break;
                    case '%': percent++; break;
                    case '|': verticalBar++; break;
                    case '*': star++; break;
                    case 'b': b++; break;
                    case 'B': B++; break;
                    case '?':
                    case '@': question_at++; break;
                    case 'Q':
                    case '!': Q_exclamation++; break;
                    case '1': one++; break;
                    case '2': two++; break;
                    case 'D': D++; break;
                    case 'S': S++; break;
                    case 'C': C++; break;
                    case 'U': U++; break;
                    case 'L': L++; break;
                    case 'o': o++; break;
                    case 't': t++; break;
                    case 'T': T++; break;
                    case '<': leftAngle++; break;
                    case '>': rightAngle++; break;
                    case '[': leftSquareBracket++; break;
                    case ']': rightSquareBracket++; break;
                }
            }

            String row = String.format(Locale.US, "%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d",
                    filename, M, F, y, Y, E_g, G, k, K, r, R, X, hashtag, percent, verticalBar, star, b, B, question_at, Q_exclamation, one, two, D, S, C, U, L, o, t, T, leftAngle, rightAngle, leftSquareBracket, rightSquareBracket);

            csv.add(row);
        }

        // Write CSV data to the output file
        Files.write(OUTPUT_FILE, csv, StandardCharsets.UTF_8);
        System.out.println("Report generated successfully at " + OUTPUT_FILE);
    }
}
