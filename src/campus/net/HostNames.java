package campus.net;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Makes this computer open the server's web names (for example http://ines.ne and http://eugene.ne) by writing them
 * into the Windows hosts file. A browser looks there before it asks any DNS server, so the names work on every
 * network, also where nobody can change the router's DNS setting. Campus Connect's lines end with {@link #TAG}
 * and are replaced, never duplicated, when the server's address changes.
 */
public final class HostNames {
    public static final String TAG = "# Campus Connect";

    private HostNames() {
    }

    public static Path file() {
        String root = System.getenv("SystemRoot");
        if (root != null && !root.isBlank()) return Path.of(root, "System32", "drivers", "etc", "hosts");
        return Path.of("/etc/hosts");
    }

    /** The names to use: valid DNS names only, lower case, without duplicates. */
    public static List<String> clean(Collection<String> names) {
        List<String> out = new ArrayList<>();
        for (String n : names) {
            if (n == null) continue;
            n = n.trim().toLowerCase(Locale.ROOT);
            if (n.matches("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+") && !out.contains(n)) out.add(n);
        }
        return out;
    }

    /** True when every name already leads to {@code ip} on this computer. */
    public static boolean pointsTo(String ip, Collection<String> names) {
        List<String> wanted = clean(names);
        if (wanted.isEmpty()) return true;
        List<String> lines;
        try {
            lines = Files.readAllLines(file(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            return false;
        }
        Map<String, String> first = new HashMap<>();
        for (String line : lines) {
            String active = line.replaceFirst("#.*", "").trim();
            if (active.isEmpty()) continue;
            String[] parts = active.split("\\s+");
            for (int i = 1; i < parts.length; i++) first.putIfAbsent(parts[i].toLowerCase(Locale.ROOT), parts[0]);
        }
        for (String n : wanted) if (!ip.equals(first.get(n))) return false;
        return true;
    }

    /** The hosts file with Campus Connect's old lines, and any other line for these names only, replaced by one new line. */
    static List<String> updated(List<String> lines, String ip, List<String> names) {
        List<String> out = new ArrayList<>();
        for (String line : lines) {
            if (line.trim().endsWith(TAG)) continue;
            String active = line.replaceFirst("#.*", "").trim();
            if (!active.isEmpty()) {
                String[] parts = active.split("\\s+");
                boolean ours = parts.length > 1;
                for (int i = 1; i < parts.length; i++) if (!names.contains(parts[i].toLowerCase(Locale.ROOT))) ours = false;
                if (ours) continue;
            }
            out.add(line);
        }
        while (!out.isEmpty() && out.get(out.size() - 1).isBlank()) out.remove(out.size() - 1);
        out.add(ip + "\t" + String.join(" ", names) + "\t" + TAG);
        return out;
    }

    /** Writes the names directly. Works only when this program may change the hosts file (run as administrator). */
    public static boolean write(String ip, Collection<String> names) {
        List<String> wanted = clean(names);
        if (wanted.isEmpty() || !NetworkInfo.isIPv4(ip)) return false;
        if (pointsTo(ip, wanted)) return true;
        try {
            Path f = file();
            List<String> lines = Files.isRegularFile(f) ? Files.readAllLines(f, StandardCharsets.ISO_8859_1) : List.of();
            Files.write(f, updated(lines, ip, wanted), StandardCharsets.ISO_8859_1);
            return pointsTo(ip, wanted);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** A PowerShell script that does the same as {@link #write}; run as administrator. */
    public static String script(String ip, Collection<String> names) {
        List<String> wanted = clean(names);
        if (wanted.isEmpty() || !NetworkInfo.isIPv4(ip)) throw new IllegalArgumentException("No valid names or address");
        String list = String.join(",", wanted.stream().map(n -> "'" + n + "'").toList());
        return "$ErrorActionPreference='Stop'\n"
                + "$f=Join-Path $env:SystemRoot 'System32\\drivers\\etc\\hosts'\n"
                + "$names=@(" + list + ")\n"
                + "$keep=New-Object System.Collections.Generic.List[string]\n"
                + "if(Test-Path $f){foreach($l in [IO.File]::ReadAllLines($f)){\n"
                + "  if($l.TrimEnd().EndsWith('" + TAG + "')){continue}\n"
                + "  $a=($l -replace '#.*','').Trim()\n"
                + "  if($a){$p=$a -split '\\s+'; if($p.Count -gt 1 -and @($p[1..($p.Count-1)] | Where-Object { $names -notcontains $_.ToLower() }).Count -eq 0){continue}}\n"
                + "  $keep.Add($l)}}\n"
                + "while($keep.Count -gt 0 -and [string]::IsNullOrWhiteSpace($keep[$keep.Count-1])){$keep.RemoveAt($keep.Count-1)}\n"
                + "$keep.Add('" + ip + "'+[char]9+'" + String.join(" ", wanted) + "'+[char]9+'" + TAG + "')\n"
                + "[IO.File]::WriteAllLines($f,$keep,[Text.Encoding]::ASCII)\n"
                + "try{Clear-DnsClientCache}catch{}\n";
    }

    /** {@code powershell -EncodedCommand} argument for a script. */
    public static String encoded(String script) {
        return Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
    }

    /**
     * Writes the names with administrator rights: Windows shows its permission prompt once. Blocks until the prompt
     * is answered (at most two minutes) and returns true when the names lead to {@code ip} afterwards.
     */
    public static boolean writeAsAdministrator(String ip, Collection<String> names) {
        if (write(ip, names)) return true;
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) return false;
        String inner = encoded(script(ip, names));
        String outer = "try{$p=Start-Process -FilePath powershell.exe -Verb RunAs -WindowStyle Hidden -Wait -PassThru "
                + "-ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-EncodedCommand','" + inner + "';exit $p.ExitCode}catch{exit 5}";
        try {
            Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded(outer))
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!p.waitFor(2, TimeUnit.MINUTES)) p.destroyForcibly();
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        return pointsTo(ip, names);
    }
}
