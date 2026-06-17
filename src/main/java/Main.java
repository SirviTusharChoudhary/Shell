import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);
        int n = 4;
        while (n > 0) {
            System.out.print("$ ");
            String command = sc.nextLine();
            String[] arr = command.split(" ");
            if (arr[0].equals("type")) {
                if (arr[1].equals("exit") || arr[1].equals("echo") || arr[1].equals("type") || arr[1].equals("pwd")) {
                    System.out.println(command.substring(5) + " is a shell builtin");
                } else {
                    String path = System.getenv("PATH");
                    boolean isValid = false;
                    for (String dir : path.split(":")) {
                        Path p = Paths.get(dir, arr[1]);

                        if (Files.isRegularFile(p) && Files.isExecutable(p)) {
                            System.out.println(arr[1] + " is " + p);
                            isValid = true;
                            break;
                        }
                    }

                    if (!isValid) {
                        System.out.println(arr[1] + ": not found");
                    }
                }

            } else if (arr[0].equals("exit")) {
                break;
            } else if (arr[0].equals("echo")) {
                System.out.println(command.substring(5));
            } else if (arr[0].equals("pwd")) {
                System.out.println(System.getProperty("user.dir"));
            }
            else {
                String path = System.getenv("PATH");
                boolean isValid = false;
                for (String dir : path.split(":")) {
                    Path p = Paths.get(dir, arr[0]);

                    if (Files.isExecutable(p)) {
                        isValid = true;
                        ProcessBuilder pb = new ProcessBuilder(arr);
                        pb.inheritIO();
                        Process pr = pb.start();
                        pr.waitFor();
                        break;
                    }
                }

                if (!isValid) {
                    System.out.println(arr[0] + ": not found");
                }
            }
        }
    }
}
