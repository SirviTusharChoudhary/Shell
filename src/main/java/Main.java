import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        // TODO: Uncomment the code below to pass the first stage
        Scanner sc = new Scanner(System.in);
        int n = 4;
        while(n > 0) {
            System.out.print("$ ");
            String command = sc.next();
            if (command.equals("exit")) {
                break;
            }
            System.out.println(command + ": command not found");
        }
    }
}
