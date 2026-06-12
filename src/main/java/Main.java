import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);
        int n = 4;
        while(n > 0) {
            System.out.print("$ ");
            String command = sc.nextLine();
            if (command.startsWith("exit")) {
                break;
            }
            else if (command.startsWith("echo")) {
                System.out.println(command.substring(5));
            }
            else {
                System.out.println(command + ": command not found");
            }
        }
    }
}
