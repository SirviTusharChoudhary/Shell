import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

public class Main {
    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);
        int n = 4;
        Path currentDir = Paths.get(System.getProperty("user.dir"));
        while (n > 0) {
            System.out.print("$ ");
            String command = sc.nextLine();
            List<String> al = parse(command);
            if (al.get(0).equals("type")) {
                if (al.get(1).equals("exit") || al.get(1).equals("echo") || al.get(1).equals("type") || al.get(1).equals("pwd")
                        || al.get(1).equals("cd")) {
                    System.out.println(command.substring(5) + " is a shell builtin");
                } else {
                    String path = System.getenv("PATH");
                    boolean isValid = false;
                    for (String dir : path.split(":")) {
                        Path p = Paths.get(dir, al.get(1));

                        if (Files.isRegularFile(p) && Files.isExecutable(p)) {
                            System.out.println(al.get(1) + " is " + p);
                            isValid = true;
                            break;
                        }
                    }

                    if (!isValid) {
                        System.out.println(al.get(1) + ": not found");
                    }
                }

            } else if (al.get(0).equals("exit")) {
                break;
            } else if (al.get(0).equals("echo")) {
                for (int i = 1; i < al.size(); i++) {
                    System.out.print(al.get(i) + " ");
                }
                System.out.println();
            } else if (al.get(0).equals("pwd")) {
                System.out.println(currentDir);
            } else if (al.get(0).equals("cd")) {
                String target = al.get(1);

                Path p;

                if (target.startsWith("/")) {
                    p = Paths.get(target);
                } else if (target.startsWith("~")) {
                    p = Paths.get(System.getenv("HOME"));
                }
                else {
                    p = currentDir.resolve(target);
                }

                p = p.normalize();

                if (Files.isDirectory(p)) {
                    currentDir = p;
                } else {
                    System.out.println(
                            "cd: " + target + ": No such file or directory");
                }
            } else {
                String path = System.getenv("PATH");
                boolean isValid = false;
                for (String dir : path.split(":")) {
                    Path p = Paths.get(dir, al.get(0));

                    if (Files.isExecutable(p)) {
                        isValid = true;
                        ProcessBuilder pb = new ProcessBuilder(al);                 
                        pb.inheritIO();
                        Process pr = pb.start();
                        pr.waitFor();
                        break;
                    }
                }

                if (!isValid) {
                    System.out.println(al.get(0) + ": not found");
                }
            }
        }
    }

    static List<String> parse(String s) {
        List<String> tokens = new ArrayList<>();
    
        StringBuilder cur = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;

     
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            
            if (c == '\\' && !inDoubleQuote && !inSingleQuote) {
                if (i+1 < s.length()) {
                    cur.append(s.charAt(i+1));
                    i++;
                }
            }
            else if (c == '\\' && inDoubleQuote) {
                if (i+1 < s.length()) {
                    cur.append(s.charAt(i+1));
                    i++;
                }
            }
            else if (c == '\'' && !inDoubleQuote) {
                inSingleQuote = !inSingleQuote;
            }
            else if (c == '\"' && !inSingleQuote) {
                inDoubleQuote = !inDoubleQuote;
            }
            else if (Character.isWhitespace(c) && !inSingleQuote && !inDoubleQuote) {
    
                if (cur.length() > 0) {
                    tokens.add(cur.toString());
                    cur.setLength(0);
                }
    
                while (i + 1 < s.length()
                        && Character.isWhitespace(s.charAt(i + 1))) {
                    i++;
                }
            }
            else {
                cur.append(c);
            }
        }
    
        if (cur.length() > 0) {
            tokens.add(cur.toString());
        }
    
        return tokens;
    }
}
