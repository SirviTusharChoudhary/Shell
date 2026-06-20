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

                boolean isPipeline = false;
                for (String part : parts) {
                    if (part.equals("|")) {
                        isPipeline = true;
                        break;
                    }
                }

                if (isPipeline) {
                    List<List<String>> commands = new ArrayList<>();
                    List<String> currentCmd = new ArrayList<>();
                    for (String part : parts) {
                        if (part.equals("|")) {
                            if (!currentCmd.isEmpty()) {
                                commands.add(currentCmd);
                                currentCmd = new ArrayList<>();
                            }
                        } else {
                            currentCmd.add(part);
                        }
                    }
                    if (!currentCmd.isEmpty()) {
                        commands.add(currentCmd);
                    }

                    boolean hasBuiltin = false;
                    for (List<String> cmd : commands) {
                        if (!cmd.isEmpty() && builtins.contains(cmd.get(0))) {
                            hasBuiltin = true;
                            break;
                        }
                    }

                    if (commands.size() == 2 && hasBuiltin) {
                        List<String> leftArgs = commands.get(0);
                        List<String> rightArgs = commands.get(1);

                        boolean leftBuiltin = builtins.contains(leftArgs.get(0));
                        boolean rightBuiltin = builtins.contains(rightArgs.get(0));

                        if (leftBuiltin && rightBuiltin) {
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
                                    if (i > 1) sb.append(" ");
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
                                    while (in.read(buf) != -1) {}
                                } catch (Exception ignored) {}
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
                    } else {
                        List<String> lastCmdArgs = commands.get(commands.size() - 1);
                        String redirectFile = null;
                        boolean writeError = false;
                        boolean append = false;

                        for (int i = 0; i < lastCmdArgs.size(); i++) {
                            String token = lastCmdArgs.get(i);
                            if (token.equals(">") || token.equals("1>")) {
                                if (i + 1 < lastCmdArgs.size()) {
                                    redirectFile = lastCmdArgs.get(i + 1);
                                    lastCmdArgs.remove(i + 1);
                                }
                                lastCmdArgs.remove(i);
                                break;
                            } else if (token.equals("2>")) {
                                if (i + 1 < lastCmdArgs.size()) {
                                    redirectFile = lastCmdArgs.get(i + 1);
                                    lastCmdArgs.remove(i + 1);
                                }
                                lastCmdArgs.remove(i);
                                writeError = true;
                                break;
                            } else if (token.equals(">>") || token.equals("1>>")) {
                                if (i + 1 < lastCmdArgs.size()) {
                                    redirectFile = lastCmdArgs.get(i + 1);
                                    lastCmdArgs.remove(i + 1);
                                }
                                lastCmdArgs.remove(i);
                                append = true;
                                break;
                            } else if (token.equals("2>>")) {
                                if (i + 1 < lastCmdArgs.size()) {
                                    redirectFile = lastCmdArgs.get(i + 1);
                                    lastCmdArgs.remove(i + 1);
                                }
                                lastCmdArgs.remove(i);
                                append = true;
                                writeError = true;
                                break;
                            }
                        }

                        List<ProcessBuilder> builders = new ArrayList<>();
                        boolean allCommandsFound = true;

                        for (List<String> cmdArgs : commands) {
                            String cmdName = cmdArgs.get(0);
                            String pathEnv = System.getenv("PATH");
                            String[] directories = pathEnv.split(File.pathSeparator);
                            File executable = null;

                            for (String dir : directories) {
                                File file = new File(dir, cmdName);
                                if (file.exists() && file.canExecute()) {
                                    executable = file;
                                    break;
                                }
                            }

                            if (executable == null) {
                                System.out.println(cmdName + ": command not found");
                                allCommandsFound = false;
                                break;
                            }

                            cmdArgs.set(0, executable.getAbsolutePath());
                            ProcessBuilder pb = new ProcessBuilder(cmdArgs);
                            pb.directory(new File(currentDirectory));
                            builders.add(pb);
                        }

                        if (!allCommandsFound) {
                            continue;
                        }

                        ProcessBuilder firstPb = builders.get(0);
                        if (background) {
                            firstPb.redirectInput(ProcessBuilder.Redirect.from(new File("/dev/null")));
                        } else {
                            firstPb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                        }

                        ProcessBuilder lastPb = builders.get(builders.size() - 1);
                        if (redirectFile == null) {
                            lastPb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                            lastPb.redirectError(ProcessBuilder.Redirect.INHERIT);
                        } else if (append) {
                            if (!writeError) {
                                lastPb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(redirectFile)));
                                lastPb.redirectError(ProcessBuilder.Redirect.INHERIT);
                            } else {
                                lastPb.redirectError(ProcessBuilder.Redirect.appendTo(new File(redirectFile)));
                                lastPb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                            }
                        } else {
                            if (!writeError) {
                                lastPb.redirectOutput(new File(redirectFile));
                                lastPb.redirectError(ProcessBuilder.Redirect.INHERIT);
                            } else {
                                lastPb.redirectError(new File(redirectFile));
                                lastPb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                            }
                        }

                        for (int i = 0; i < builders.size() - 1; i++) {
                            builders.get(i).redirectError(ProcessBuilder.Redirect.INHERIT);
                        }

                        List<Process> processes = ProcessBuilder.startPipeline(builders);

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

                            Process lastProcess = processes.get(processes.size() - 1);
                            Job job = new Job(assignedJobId, lastProcess, cleanedCommand);
                            jobs.add(job);

                            System.out.println("[" + assignedJobId + "] " + lastProcess.pid());
                        } else {
                            for (Process proc : processes) {
                                proc.waitFor();
                            }
                        }
                        continue;
                    }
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