package io.zkwebui.e2e;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.logging.LogType;
import org.openqa.selenium.logging.LoggingPreferences;
import org.openqa.selenium.remote.CapabilityType;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.net.URI;
import java.time.Duration;
import java.util.logging.Level;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end test that drives a real Chromium browser (in the Selenium container) through the full
 * OIDC authorization-code login against the mock Entra ID provider and then exercises the UI:
 * create a node, add a property, and verify the change is audited in history.
 *
 * <p>Runs only under the {@code e2e} Maven profile against the running docker-compose stack.</p>
 */
@Tag("e2e")
class E2ETest {

    private static final String SELENIUM_URL =
            System.getenv().getOrDefault("SELENIUM_URL", "http://localhost:4444");
    private static final String APP =
            System.getenv().getOrDefault("APP_BASE_URL", "http://app:9090");
    private static final String NODE = "e2enode";

    private static RemoteWebDriver driver;
    private static WebDriverWait wait;

    @BeforeAll
    static void setup() throws Exception {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage",
                "--disable-gpu", "--window-size=1400,900");
        LoggingPreferences logs = new LoggingPreferences();
        logs.enable(LogType.BROWSER, Level.ALL);
        options.setCapability(CapabilityType.LOGGING_PREFS, logs);
        options.setCapability("goog:loggingPrefs", logs);
        driver = new RemoteWebDriver(URI.create(SELENIUM_URL + "/wd/hub").toURL(), options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(30));
    }

    @AfterAll
    static void teardown() {
        if (driver != null) {
            driver.quit();
        }
    }

    @Test
    void fullJourney() {
        // 1. Login page is public and offers OIDC sign-in.
        driver.get(APP + "/login");
        WebElement signIn = wait.until(ExpectedConditions.elementToBeClickable(By.id("oidcLogin")));
        assertTrue(driver.getPageSource().contains("Sign in with Entra ID"));

        // 2. Click through the OIDC authorization-code flow (auto-login at the mock provider).
        signIn.click();
        wait.until(ExpectedConditions.urlContains("/home"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(
                By.tagName("body"), "e2e-admin@corp"));
        assertTrue(driver.getPageSource().contains("ADMIN"), "admin role badge should be shown");

        // 3. Create a node via the Add Node modal.
        wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("[data-bs-target='#addNodeModal']"))).click();
        WebElement newNode = wait.until(ExpectedConditions.elementToBeClickable(By.id("newNode")));
        newNode.clear();
        newNode.sendKeys(NODE);
        clickSubmit("Save Node");
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("body"), "Node created!"));

        // 4. The new node appears in the interactive tree; selecting it loads its properties
        //    in place (no full page reload), then add a property.
        By treeNode = By.xpath("//span[contains(@class,'tree-name') and normalize-space(text())='" + NODE + "']");
        WebElement nodeEl = wait.until(ExpectedConditions.elementToBeClickable(treeNode));
        // The selection listener lives on .tree-label; click it via script to avoid scroll/overlay flakiness.
        ((JavascriptExecutor) driver).executeScript(
                "(arguments[0].closest('.tree-label') || arguments[0]).click();", nodeEl);
        try {
            wait.until(ExpectedConditions.textToBePresentInElementLocated(By.id("currentPathLabel"), NODE));
        } catch (RuntimeException ex) {
            dumpDiagnostics();
            throw ex;
        }
        wait.until(ExpectedConditions.elementToBeClickable(By.id("addPropertyBtn"))).click();
        WebElement propName = wait.until(ExpectedConditions.elementToBeClickable(By.id("newProperty")));
        propName.clear();
        propName.sendKeys("color");
        WebElement propValue = driver.findElement(By.id("newValue"));
        propValue.clear();
        propValue.sendKeys("blue");
        clickSubmit("Save Property");
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("body"), "Property saved!"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.id("leafTable"), "blue"));

        // 5. Verify the change was audited in history.
        driver.get(APP + "/history");
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("body"), NODE));
        assertTrue(driver.getPageSource().contains("e2e-admin@corp"));

        // 6. Logout returns to the public login page.
        driver.get(APP + "/home");
        wait.until(ExpectedConditions.elementToBeClickable(By.id("logoutBtn"))).click();
        wait.until(ExpectedConditions.elementToBeClickable(By.id("oidcLogin")));
        assertTrue(driver.getCurrentUrl().contains("/login"));
    }

    private void clickSubmit(String value) {
        driver.findElement(By.cssSelector("button[name='action'][value='" + value + "']")).click();
    }

    private void dumpDiagnostics() {
        try {
            System.out.println("==== E2E DIAGNOSTICS ====");
            System.out.println("url = " + driver.getCurrentUrl());
            Object state = ((JavascriptExecutor) driver).executeScript(
                    "return JSON.stringify({"
                  + "currentPathLabel: (document.getElementById('currentPathLabel')||{}).textContent,"
                  + "hasHomeJs: typeof window.bootstrap,"
                  + "treeHtml: (document.getElementById('zkTree')||{}).innerHTML,"
                  + "labelHasHandler: !!document.querySelector('.tree-label')"
                  + "});");
            System.out.println("state = " + state);
            driver.manage().logs().get(LogType.BROWSER).forEach(e ->
                    System.out.println("console: [" + e.getLevel() + "] " + e.getMessage()));
            System.out.println("==== END DIAGNOSTICS ====");
        } catch (Exception e) {
            System.out.println("diagnostics failed: " + e.getMessage());
        }
    }
}
