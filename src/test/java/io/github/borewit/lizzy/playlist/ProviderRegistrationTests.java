package io.github.borewit.lizzy.playlist;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The providers are registered twice: in <code>module-info.java</code> for an application on the module path,
 * and in <code>META-INF/services</code> for an application on the class path.
 * The providers are tried in the order they are registered in.
 */
@DisplayName("Registration of the playlist providers")
public class ProviderRegistrationTests {

  private static final Path MODULE_INFO = Paths.get("src", "main", "java", "module-info.java");

  private static final Path SERVICES = Paths.get("src", "main", "resources", "META-INF", "services");

  @Test
  @DisplayName("The playlist providers are registered in the same order for the module path and the class path")
  public void samePlaylistProviders() throws IOException {
    final List<String> providers = providersInModuleInfo(SpecificPlaylistProvider.class);

    assertFalse(providers.isEmpty(), "Providers in module-info.java");
    assertEquals(providersInServices(SpecificPlaylistProvider.class), providers);
  }

  @Test
  @DisplayName("The M3U provider is tried last, as it can match almost everything")
  public void m3uIsLast() throws IOException {
    final List<String> providers = providersInModuleInfo(SpecificPlaylistProvider.class);

    assertTrue(providers.get(providers.size() - 1).endsWith(".M3UProvider"), providers.toString());
  }

  @Test
  @DisplayName("The other services are registered the same for the module path and the class path")
  public void sameOtherProviders() throws IOException {
    try (java.util.stream.Stream<Path> services = Files.list(SERVICES)) {
      for (Path service : services.collect(Collectors.toList())) {
        final String serviceName = service.getFileName().toString();
        assertEquals(providersIn(service), providersInModuleInfo(serviceName), serviceName);
      }
    }
  }

  @Test
  @DisplayName("The providers the factory gives are in the registered order")
  public void factoryKeepsOrder() throws IOException {
    final List<String> loaded = SpecificPlaylistFactory.getInstance().getProviders().stream()
      .map(provider -> provider.getClass().getName())
      .collect(Collectors.toList());

    assertEquals(providersInServices(SpecificPlaylistProvider.class), loaded);
  }

  private static List<String> providersInServices(final Class<?> service) throws IOException {
    return providersIn(SERVICES.resolve(service.getName()));
  }

  private static List<String> providersIn(final Path serviceFile) throws IOException {
    return Files.readAllLines(serviceFile, StandardCharsets.UTF_8).stream()
      .map(line -> line.replaceFirst("#.*", "").trim())
      .filter(line -> !line.isEmpty())
      .collect(Collectors.toList());
  }

  private static List<String> providersInModuleInfo(final Class<?> service) throws IOException {
    return providersInModuleInfo(service.getName());
  }

  private static List<String> providersInModuleInfo(final String serviceName) throws IOException {
    // Without comments
    final String moduleInfo = new String(Files.readAllBytes(MODULE_INFO), StandardCharsets.UTF_8)
      .replaceAll("(?s)/\\*.*?\\*/", "")
      .replaceAll("//[^\\n]*", "");
    final Matcher matcher = Pattern.compile("provides\\s+" + Pattern.quote(serviceName) + "\\s+with\\s+([^;]+);").matcher(moduleInfo);
    final List<String> providers = new ArrayList<>();
    if (matcher.find()) {
      Arrays.stream(matcher.group(1).split(",")).map(String::trim).forEach(providers::add);
    }
    return providers;
  }
}
