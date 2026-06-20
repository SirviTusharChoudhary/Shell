import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.Set;

class Job {
    int jobId;
    long pid;
    String command;
    Process process;

    Job(int jobId, Process process, String command) {
        this.jobId = jobId;
        this.process = process;
        this.pid = process.pid();
        this.command = command;
    }
}

public class Main {
    @SuppressWarnings("resource")
    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);
        String currentDirectory = System.getProperty("user.dir");
        Set<String> builtins = Set.of("echo", "exit", "type", "pwd", "cd", "jobs");
        List<Job> jobs = new ArrayList<>();

        while (true) {
            // --- AUTOMATIC REAPING BEFORE EACH PROMPT ---
            int n = jobs.size();
            for (int i = 0; i < n; i++) {
                Job job = jobs.get(i);
                if (!job.process.isAlive()) {
                    char marker = ' ';
                    if (i == n - 1) {
                        marker = '+';
                    } else if (i == n - 2) {
                        marker = '-';
                    }

                    System.out.printf(
                        "[%d]%c  %-20s%s%n",
                        job.jobId,
                        marker,
                        "Done",
                        job.command
                    );
                }
            }
            // Remove completed jobs from the job table
            jobs.removeIf(job -> !job.process.isAlive());

            // Print the prompt
            System.out.print("$ ");
            String input = sc.nextLine();
            boolean background = false;

            if (input.equals("exit")) {
                break;
            } else if (input.equals("pwd")) {
                System.out.println(currentDirectory);
            } else if (input.startsWith("cd ")) {
                String directory = input.substring(3);
                if (directory.equals("~")) {
                    currentDirectory = System.getenv("HOME");
                } else {
                    File dir;
                    if (directory.startsWith("/")) {
                        dir = new File(directory);
                    } else {
                        dir = new File(currentDirectory, directory);
                    }
                    if (dir.exists() && dir.isDirectory()) {
                        currentDirectory = dir.getCanonicalPath();
                    } else {
                        System.out.println("cd: " + directory + ": No such file or directory");
                    }
                }
            } else if (input.startsWith("type ")) { 
                String cmd = input.substring(5);
                if (builtins.contains(cmd)) {
                    System.out.println(cmd + " is a shell builtin");
                } else {
                    String pathEnv = System.getenv("PATH");
                    String directories[] = pathEnv.split(File.pathSeparator);
                    boolean found = false;
                    for (String dir : directories) {
                        File file = new File(dir, cmd);
                        if (file.exists() && file.canExecute()) {
                            System.out.println(cmd + " is " + file.getAbsolutePath());
                            found = true;
                            break;
                        }
                    }
                    if (!found)
                        System.out.println(cmd + ": not found");
                }
            } else if (input.startsWith("jobs")) {
                int currentJobsCount = jobs.size();
                for (int i = 0; i < currentJobsCount; i++) {
                    Job job = jobs.get(i);
                    char marker = ' ';
                    if (i == currentJobsCount - 1) {
                        marker = '+';
                    } else if (i == currentJobsCount - 2) {
                        marker = '-';
                    }

                    String status = job.process.isAlive() ? "Running" : "Done";

                    System.out.printf(
                            "[%d]%c  %-20s%s%n",
                            job.jobId,
                            marker,
                            status,
                            job.command
                    );
                }
                jobs.removeIf(job -> !job.process.isAlive());                
            } else {
                List<String> parts = new ArrayList<>();
                StringBuilder current = new StringBuilder();
                boolean inSingleQuote = false;
                boolean inDoubleQuote = false;

                for (int i = 0; i < input.length(); i++) {
                    char c = input.charAt(i);
                    if (c == '\\' && !inSingleQuote && !inDoubleQuote) {
                        if (i + 1 < input.length()) {
                            current.append(input.charAt(i + 1));
                            i++;
                        }
                    } else if (inDoubleQuote && c == '\\') {
                        if (i + 1 < input.length()) {
                            char next = input.charAt(i + 1);
                            if (next == '"' || next == '\\') {
                                current.append(next);
                                i++;
                                continue;
                            } else {
                                current.append('\\');
                                continue;
                            }
                        }
                    } else if (c == '\'' && !inDoubleQuote) {
                        inSingleQuote = !inSingleQuote;
                    } else if (c == '"' && !inSingleQuote) {
                        inDoubleQuote = !inDoubleQuote;
                    } else if (c == ' ' && !inSingleQuote && !inDoubleQuote) {
                        if (current.length() > 0) {
                            parts.add(current.toString());
                            current.setLength(0);
                        }
                    } else {
                        current.append(c);
                    }
                }
                if (current.length() > 0) {
                    parts.add(current.toString());
                }

                if (parts.isEmpty()) {
                    continue;
                }

                String redirectFile = null;
                boolean writeError = false;
                boolean append = false;

                for (int i = 0; i < parts.size(); i++) {
                    String token = parts.get(i);
                    if (token.equals(">") || token.equals("1>")) {
                        if (i + 1 < parts.size()) {
                            redirectFile = parts.get(i + 1);
                            parts.remove(i + 1);
                        }
                        parts.remove(i);
                        break;
                    } else if (token.equals("2>")) {
                        if (i + 1 < parts.size()) {
                            redirectFile = parts.get(i + 1);
                            parts.remove(i + 1);
                        }
                        parts.remove(i);
                        writeError = true;
                        break;
                    } else if (token.equals(">>") || token.equals("1>>")) {
                        if (i + 1 < parts.size()) {
                            redirectFile = parts.get(i + 1);
                            parts.remove(i + 1);
                        }
                        parts.remove(i);
                        append = true;
                        break;
                    } else if (token.equals("2>>")) {
                        if (i + 1 < parts.size()) {
                            redirectFile = parts.get(i + 1);
                            parts.remove(i + 1);
                        }
                        parts.remove(i);
                        append = true;
                        writeError = true;
                        break;
                    }
                }

                if (!parts.isEmpty() && parts.get(parts.size() - 1).equals("&")) {
                    background = true;
                    parts.remove(parts.size() - 1);
                }

                String command = parts.get(0);

                if (command.equals("echo")) {
                    StringBuilder echoOutput = new StringBuilder();
                    for (int i = 1; i < parts.size(); i++) {
                        echoOutput.append(parts.get(i));
                        if (i < parts.size() - 1) {
                            echoOutput.append(" ");
                        }
                    }

                    if (redirectFile != null) {
                        if (writeError) {
                            System.out.println(echoOutput.toString());
                            new File(redirectFile).createNewFile();
                        } else {
                            try (PrintWriter writer = new PrintWriter(new FileWriter(redirectFile, append))) {
                                writer.println(echoOutput.toString());
                            }
                        }
                    } else {
                        System.out.println(echoOutput.toString());
                    }
                    continue;
                }

                String pathEnv = System.getenv("PATH");
                String directories[] = pathEnv.split(File.pathSeparator);
                File executable = null;

                for (String dir : directories) {
                    File file = new File(dir, command);
                    if (file.exists() && file.canExecute()) {
                        executable = file;
                        break;
                    }
                }

                if (executable != null) {
                    ProcessBuilder pb = new ProcessBuilder(parts);
                    if (redirectFile == null) {
                        pb.inheritIO();
                    } else if (append) {
                        if (!writeError) {
                            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(redirectFile)));
                            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                        } else {
                            pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(redirectFile)));
                            pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        }
                    } else {
                        if (!writeError) {
                            pb.redirectOutput(new File(redirectFile));
                            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                        } else {
                            pb.redirectError(new File(redirectFile));
                            pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        }
                    }
                    Process p = pb.start();
                    if (background) {
                        int assignedJobId = 1;
                        if (!jobs.isEmpty()) {
                            int maxId = 0;
                            for (Job j : jobs) {
                                if (j.jobId > maxId) {
                                    maxId = j.jobId;
                                }
                            }
                            assignedJobId = maxId + 1;
                        }

                        String cleanedCommand = input.trim();
                        if (cleanedCommand.endsWith("&")) {
                            cleanedCommand = cleanedCommand.substring(0, cleanedCommand.length() - 1).trim();
                        }
                        
                        Job job = new Job(assignedJobId, p, cleanedCommand);
                        jobs.add(job);
                        System.out.println("[" + assignedJobId + "] " + p.pid());
                    } else {
                        p.waitFor();
                    }
                } else {
                    System.out.println(command + ": command not found");
                }
            }
        }
    }
}