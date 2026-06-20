import java.io.File;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.OutputStream;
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
                            job.command);
                }
            }
            jobs.removeIf(job -> !job.process.isAlive());

            System.out.print("$ ");
            if (!sc.hasNextLine())
                break;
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
                            job.command);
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
                    } else if (c == '|' && !inSingleQuote && !inDoubleQuote) {
                        if (current.length() > 0) {
                            parts.add(current.toString());
                            current.setLength(0);
                        }
                        parts.add("|");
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

                if (!parts.isEmpty() && parts.get(parts.size() - 1).equals("&")) {
                    background = true;
                    parts.remove(parts.size() - 1);
                }

                int pipeIndex = -1;
                for (int i = 0; i < parts.size(); i++) {
                    if (parts.get(i).equals("|")) {
                        pipeIndex = i;
                        break;
                    }
                }

                if (pipeIndex != -1) {
                    List<String> leftArgs = new ArrayList<>(parts.subList(0, pipeIndex));
                    List<String> rightArgs = new ArrayList<>(parts.subList(pipeIndex + 1, parts.size()));

                    if (leftArgs.isEmpty() || rightArgs.isEmpty()) {
                        System.out.println("Invalid pipeline syntax");
                        continue;
                    }

                    boolean leftBuiltin = builtins.contains(leftArgs.get(0));
                    boolean rightBuiltin = builtins.contains(rightArgs.get(0));

                    if (leftBuiltin && rightBuiltin) {

                        // echo hello | type exit
                        String cmd = rightArgs.get(0);

                        if (cmd.equals("type")) {
                            String target = rightArgs.get(1);

                            if (builtins.contains(target)) {
                                System.out.println(target + " is a shell builtin");
                            } else {
                                System.out.println(target + ": not found");
                            }
                        }

                        continue;
                    }

                    if (leftBuiltin && !rightBuiltin) {

                        String output = "";

                        if (leftArgs.get(0).equals("echo")) {
                            StringBuilder sb = new StringBuilder();

                            for (int i = 1; i < leftArgs.size(); i++) {
                                if (i > 1)
                                    sb.append(" ");
                                sb.append(leftArgs.get(i));
                            }

                            output = sb.toString() + "\n";
                        } else if (leftArgs.get(0).equals("pwd")) {
                            output = currentDirectory + "\n";
                        }

                        String rightCmd = rightArgs.get(0);

                        String pathEnv = System.getenv("PATH");
                        String[] directories = pathEnv.split(File.pathSeparator);

                        File rightExecutable = null;

                        for (String dir : directories) {
                            File file = new File(dir, rightCmd);
                            if (file.exists() && file.canExecute()) {
                                rightExecutable = file;
                                break;
                            }
                        }

                        if (rightExecutable == null) {
                            System.out.println(rightCmd + ": command not found");
                            continue;
                        }

                        rightArgs.set(0, rightExecutable.getAbsolutePath());

                        ProcessBuilder pb = new ProcessBuilder(rightArgs);

                        pb.redirectInput(ProcessBuilder.Redirect.PIPE);
                        pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);

                        Process p = pb.start();

                        try (OutputStream os = p.getOutputStream()) {
                            os.write(output.getBytes());
                        }

                        p.waitFor();
                        continue;
                    }

                    if (!leftBuiltin && rightBuiltin) {

                        String leftCmd = leftArgs.get(0);

                        String pathEnv = System.getenv("PATH");
                        String[] directories = pathEnv.split(File.pathSeparator);

                        File leftExecutable = null;

                        for (String dir : directories) {
                            File file = new File(dir, leftCmd);
                            if (file.exists() && file.canExecute()) {
                                leftExecutable = file;
                                break;
                            }
                        }

                        if (leftExecutable == null) {
                            System.out.println(leftCmd + ": command not found");
                            continue;
                        }

                        leftArgs.set(0, leftExecutable.getAbsolutePath());

                        ProcessBuilder pb = new ProcessBuilder(leftArgs);
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);

                        Process p = pb.start();

                        Thread drain = new Thread(() -> {
                            try (InputStream in = p.getInputStream()) {
                                byte[] buf = new byte[8192];
                                while (in.read(buf) != -1) {
                                }
                            } catch (Exception ignored) {
                            }
                        });

                        drain.start();

                        String cmd = rightArgs.get(0);

                        if (cmd.equals("type")) {
                            String target = rightArgs.get(1);

                            if (builtins.contains(target)) {
                                System.out.println(target + " is a shell builtin");
                            } else {
                                System.out.println(target + ": not found");
                            }
                        }

                        p.waitFor();
                        drain.join();

                        continue;
                    }

                    String redirectFile = null;
                    boolean writeError = false;
                    boolean append = false;

                    for (int i = 0; i < rightArgs.size(); i++) {
                        String token = rightArgs.get(i);
                        if (token.equals(">") || token.equals("1>")) {
                            if (i + 1 < rightArgs.size()) {
                                redirectFile = rightArgs.get(i + 1);
                                rightArgs.remove(i + 1);
                            }
                            rightArgs.remove(i);
                            break;
                        } else if (token.equals("2>")) {
                            if (i + 1 < rightArgs.size()) {
                                redirectFile = rightArgs.get(i + 1);
                                rightArgs.remove(i + 1);
                            }
                            rightArgs.remove(i);
                            writeError = true;
                            break;
                        } else if (token.equals(">>") || token.equals("1>>")) {
                            if (i + 1 < rightArgs.size()) {
                                redirectFile = rightArgs.get(i + 1);
                                rightArgs.remove(i + 1);
                            }
                            rightArgs.remove(i);
                            append = true;
                            break;
                        } else if (token.equals("2>>")) {
                            if (i + 1 < rightArgs.size()) {
                                redirectFile = rightArgs.get(i + 1);
                                rightArgs.remove(i + 1);
                            }
                            rightArgs.remove(i);
                            append = true;
                            writeError = true;
                            break;
                        }
                    }

                    String leftCmd = leftArgs.get(0);
                    String rightCmd = rightArgs.get(0);

                    String pathEnv = System.getenv("PATH");
                    String directories[] = pathEnv.split(File.pathSeparator);

                    File leftExecutable = null;
                    File rightExecutable = null;

                    for (String dir : directories) {
                        if (leftExecutable == null) {
                            File file = new File(dir, leftCmd);
                            if (file.exists() && file.canExecute())
                                leftExecutable = file;
                        }
                        if (rightExecutable == null) {
                            File file = new File(dir, rightCmd);
                            if (file.exists() && file.canExecute())
                                rightExecutable = file;
                        }
                    }

                    if (leftExecutable == null) {
                        System.out.println(leftCmd + ": command not found");
                        continue;
                    }
                    if (rightExecutable == null) {
                        System.out.println(rightCmd + ": command not found");
                        continue;
                    }

                    leftArgs.set(0, leftExecutable.getAbsolutePath());
                    rightArgs.set(0, rightExecutable.getAbsolutePath());

                    ProcessBuilder pbLeft = new ProcessBuilder(leftArgs);
                    ProcessBuilder pbRight = new ProcessBuilder(rightArgs);

                    pbLeft.directory(new File(currentDirectory));
                    pbRight.directory(new File(currentDirectory));

                    if (background) {
                        pbLeft.redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")));
                    } else {
                        pbLeft.redirectInput(ProcessBuilder.Redirect.INHERIT);
                    }
                    pbLeft.redirectError(ProcessBuilder.Redirect.INHERIT);

                    if (redirectFile == null) {
                        pbRight.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        pbRight.redirectError(ProcessBuilder.Redirect.INHERIT);
                    } else if (append) {
                        if (!writeError) {
                            pbRight.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(redirectFile)));
                            pbRight.redirectError(ProcessBuilder.Redirect.INHERIT);
                        } else {
                            pbRight.redirectError(ProcessBuilder.Redirect.appendTo(new File(redirectFile)));
                            pbRight.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        }
                    } else {
                        if (!writeError) {
                            pbRight.redirectOutput(new File(redirectFile));
                            pbRight.redirectError(ProcessBuilder.Redirect.INHERIT);
                        } else {
                            pbRight.redirectError(new File(redirectFile));
                            pbRight.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        }
                    }

                    pbLeft.redirectOutput(ProcessBuilder.Redirect.PIPE);
                    pbRight.redirectInput(ProcessBuilder.Redirect.PIPE);

                    Process procLeft = pbLeft.start();
                    Process procRight = pbRight.start();

                    Thread pipeThread = new Thread(() -> {
                        try (
                                InputStream leftOut = procLeft.getInputStream();
                                OutputStream rightIn = procRight.getOutputStream()) {
                            byte[] buffer = new byte[8192];
                            int bytesRead;

                            while ((bytesRead = leftOut.read(buffer)) != -1) {
                                try {
                                    rightIn.write(buffer, 0, bytesRead);
                                    rightIn.flush();
                                } catch (java.io.IOException e) {
                                    break;
                                }
                            }
                        } catch (Exception ignored) {
                        }
                    });

                    pipeThread.setDaemon(true);
                    pipeThread.start();

                    if (background) {
                        int assignedJobId = 1;
                        if (!jobs.isEmpty()) {
                            int maxId = 0;
                            for (Job j : jobs) {
                                maxId = Math.max(maxId, j.jobId);
                            }
                            assignedJobId = maxId + 1;
                        }

                        String cleanedCommand = input.trim();
                        if (cleanedCommand.endsWith("&")) {
                            cleanedCommand = cleanedCommand.substring(0, cleanedCommand.length() - 1).trim();
                        }

                        Job job = new Job(assignedJobId, procRight, cleanedCommand);
                        jobs.add(job);

                        System.out.println("[" + assignedJobId + "] " + procRight.pid());
                    } else {

                        procRight.waitFor();

                        if (procLeft.isAlive()) {
                            procLeft.destroyForcibly();
                        }

                        pipeThread.join();
                    }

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

                    if (background) {
                        pb.redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")));
                        pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                    } else {
                        if (redirectFile == null) {
                            pb.inheritIO();
                        }
                    }

                    if (redirectFile != null) {
                        if (append) {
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
                    }

                    Process p = pb.start();
                    if (background) {
                        int assignedJobId = 1;
                        if (!jobs.isEmpty()) {
                            int maxId = 0;
                            for (Job j : jobs) {
                                if (j.jobId > maxId)
                                    maxId = j.jobId;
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