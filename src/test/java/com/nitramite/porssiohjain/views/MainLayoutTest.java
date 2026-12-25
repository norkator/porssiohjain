package com.nitramite.porssiohjain.views;

import com.nitramite.porssiohjain.entity.AccountEntity;
import com.nitramite.porssiohjain.services.AuthService;
import com.nitramite.porssiohjain.services.DeviceService;
import com.nitramite.porssiohjain.services.I18nService;
import com.nitramite.porssiohjain.services.ServiceNoticeService;
import com.nitramite.porssiohjain.services.models.ServiceNoticeResponse;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.Location;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import com.vaadin.flow.server.VaadinSession;
import org.springframework.context.support.ResourceBundleMessageSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MainLayoutTest {
    private MainLayout layout;
    private UI ui;

    @BeforeEach
    void setup() {
        ui = spy(new UI());
        var page = mock(com.vaadin.flow.component.page.Page.class);
        when(page.getHistory()).thenReturn(mock(com.vaadin.flow.component.page.History.class));
        doReturn(page).when(ui).getPage();
        UI.setCurrent(ui);
        var notices = mock(ServiceNoticeService.class);
        when(notices.getNotice(any())).thenReturn(new ServiceNoticeResponse(false, "", null));
        var translations = mock(I18nService.class, invocation -> invocation.getMethod().getName().equals("t")
                ? invocation.getArgument(0) : null);
        layout = new MainLayout(mock(AuthService.class), translations, notices, mock(DeviceService.class), mock(com.nitramite.porssiohjain.services.FeatureRequestService.class));
    }

    @AfterEach
    void cleanup() {
        UI.setCurrent(null);
    }

    @Test
    void navigationRetainsOtherWindowsAndTheirState() {
        Div devices = new Div("unsaved form state");
        navigate("device", devices);
        layout.removeRouterLayoutContent(devices);
        navigate("controls", new Div());
        assertEquals(2, windows().size());
        assertTrue(devices.getParent().isPresent());
        assertEquals("unsaved form state", devices.getText());
        navigate("desktop", new Div());
        assertEquals(2, windows().size());
    }

    @Test
    void sameRouteReplacesContentAndRetainsFrameAndTask() {
        Div old = new Div();
        navigate("device", old);
        Component oldFrame = windows().getFirst();
        layout.removeRouterLayoutContent(old);
        navigate("device", new Div());
        assertEquals(1, windows().size());
        assertSame(oldFrame, windows().getFirst());
        assertTrue(old.getParent().isEmpty());
        assertEquals(1, tasks().size());
    }

    @Test
    void taskbarMinimizesRestoresAndSwitchesWithoutRemovingViews() {
        navigate("device", new Div());
        Component first = windows().getFirst();
        Button task = tasks().getFirst();
        task.click();
        assertFalse(first.isVisible());
        task.click();
        assertTrue(first.isVisible());
        navigate("controls", new Div());
        task.click();
        assertTrue(first.isVisible());
        assertTrue(first.getElement().getClassList().contains("retro-window-active"));
        assertEquals(2, windows().size());
    }

    @Test
    void newWindowsStartMaximized() {
        navigate("device", new Div());
        assertTrue(windows().getFirst().getElement().getClassList().contains("retro-window-maximized"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "fi"})
    void supportBannerIdentifiesEffectiveAccountAcrossWindowSwitchingAndClearsWhenReturning(String language) {
        assertFalse(impersonationBanner().isVisible());
        var auth = mock(AuthService.class);
        var effective = new AtomicReference<>(AccountEntity.builder().id(9L).email("customer@example.test").build());
        var notices = mock(ServiceNoticeService.class);
        when(notices.getNotice(any())).thenReturn(new ServiceNoticeResponse(false, "", null));
        var messages = new ResourceBundleMessageSource();
        messages.setBasename("translations/messages");
        messages.setDefaultEncoding("UTF-8");
        ui.setLocale(Locale.of(language));
        try (var accounts = mockStatic(ViewAuthUtils.class)) {
            accounts.when(() -> ViewAuthUtils.findAuthenticatedAccount(auth)).thenAnswer(invocation -> effective.get());
            accounts.when(ViewAuthUtils::isImpersonating).thenReturn(true);
            layout = new MainLayout(auth, new I18nService(messages), notices, mock(DeviceService.class), mock(com.nitramite.porssiohjain.services.FeatureRequestService.class));
            Component banner = impersonationBanner();
            assertTrue(banner.isVisible());
            String text = banner.getElement().getTextRecursively();
            assertTrue(text.contains("customer@example.test (#9)"));
            assertTrue(text.contains(language.equals("fi") ? "Käyttäjänä" : "Viewing as"));
            assertTrue(text.contains(language.equals("fi") ? "Palaa ylläpitäjäksi" : "Return to admin"));
            assertTrue(layout.hasClassName("retro-impersonating"));
            navigate("controls", new Div());
            navigate("device", new Div());
            tasks().getFirst().click();
            assertSame(banner, impersonationBanner());
            assertTrue(banner.isVisible());
            assertTrue(windows().stream().noneMatch(window -> children(window).anyMatch(banner::equals)));

            effective.set(AccountEntity.builder().id(9L).build());
            navigate("desktop", new Div());
            assertTrue(banner.getElement().getTextRecursively().contains("#9"));
            assertFalse(banner.getElement().getTextRecursively().contains("customer@example.test"));
            accounts.when(ViewAuthUtils::isImpersonating).thenReturn(false);
            effective.set(AccountEntity.builder().id(1L).admin(true).build());
            navigate("desktop", new Div());
            assertFalse(banner.isVisible());
            assertFalse(layout.hasClassName("retro-impersonating"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"retro-return-admin", "retro-menu-item"})
    void returningFromBannerOrStartProtectsDraftsBeforeClearingImpersonation(String entrypoint) {
        var auth = mock(AuthService.class);
        var notices = mock(ServiceNoticeService.class);
        when(notices.getNotice(any())).thenReturn(new ServiceNoticeResponse(false, "", null));
        var translations = mock(I18nService.class, invocation -> invocation.getArgument(0));
        doReturn(java.util.Optional.empty()).when(ui).navigate(DesktopView.class);
        try (var accounts = mockStatic(ViewAuthUtils.class)) {
            accounts.when(() -> ViewAuthUtils.findAuthenticatedAccount(auth)).thenReturn(AccountEntity.builder().id(9L).build());
            accounts.when(ViewAuthUtils::isImpersonating).thenReturn(true);
            layout = new MainLayout(auth, translations, notices, mock(DeviceService.class), mock(com.nitramite.porssiohjain.services.FeatureRequestService.class));
            Div draft = new Div("Unsaved support changes");
            navigate("controls/42", draft);
            DesktopFormState.markDirty(draft);
            Button action = children(layout).filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(button -> button.hasClassName(entrypoint) && (entrypoint.equals("retro-return-admin")
                            || button.getText().equals("home.stopImpersonating"))).findFirst().orElseThrow();
            action.click();
            accounts.verify(ViewAuthUtils::stopImpersonating, never());
            verify(ui, never()).navigate(DesktopView.class);
            confirmButton("common.cancel").click();
            assertTrue(DesktopFormState.isDirty(draft));
            accounts.verify(ViewAuthUtils::stopImpersonating, never());

            action.click();
            confirmButton("desktop.discard").click();
            accounts.verify(ViewAuthUtils::stopImpersonating);
            verify(ui).navigate(DesktopView.class);
            verify(ui.getPage()).reload();
            assertFalse(DesktopFormState.isDirty(draft));
        }
    }

    @Test
    void switchingToUserPreviewDiscardsRetainedAdminWindow() {
        var effective = new AtomicReference<>(AccountEntity.builder().admin(true).build());
        try (var accounts = mockStatic(ViewAuthUtils.class)) {
            accounts.when(() -> ViewAuthUtils.findAuthenticatedAccount(any(AuthService.class)))
                    .thenAnswer(invocation -> effective.get());
            navigate("admin/users", new Div("user listing"));
            navigate("device", new Div("device state"));
            assertEquals(2, windows().size());

            effective.set(AccountEntity.builder().admin(false).build());
            navigate("desktop", new Div());

            assertEquals(1, windows().size());
            assertEquals(1, tasks().size());
            assertFalse(layout.getElement().getTextRecursively().contains("user listing"));
            assertTrue(layout.getElement().getTextRecursively().contains("device state"));
        }
    }

    @Test
    void desktopContainsEveryStartFeatureAndLogout() {
        Component icons = layout.getChildren().flatMap(Component::getChildren)
                .filter(c -> c.getElement().getClassList().contains("retro-icons")).findFirst().orElseThrow();
        List<String> labels = icons.getChildren().map(c -> c.getElement().getTextRecursively()).toList();
        assertEquals(List.of("home.myDevices", "home.myControls", "home.weatherControls",
                "home.heatingPlanner", "home.loadShedding", "home.powerplant", "home.nuclearPower", "home.solarAnglePlanner",
                "home.myProduction", "home.powerLimits", "home.dashboard", "home.forecasts", "home.measurements", "home.waterMeters", "home.settings", "featureRequest.title", "desktop.googlePlay", "home.buyMeACoffee", "home.logout"), labels);
    }

    @Test
    void forecastsUseTheSharedIconAndTitleAndRetainTheirWindow() {
        Div forecasts = new Div("forecast selection");
        navigate("forecasts", forecasts);
        Component frame = windows().getFirst();
        assertTrue(frame.getElement().getTextRecursively().contains("home.forecasts"));
        assertTrue(children(frame).anyMatch(c -> "icons/desktop/forecasts.svg".equals(c.getElement().getAttribute("src"))));
        assertTrue(children(tasks().getFirst()).anyMatch(c -> "icons/desktop/forecasts.svg".equals(c.getElement().getAttribute("src"))));
        navigate("device", new Div());
        tasks().getFirst().click();
        assertSame(frame, windows().getFirst());
        assertTrue(frame.isVisible());
        assertTrue(forecasts.getParent().isPresent());
        assertEquals("forecast selection", forecasts.getText());
    }

    @Test
    void nuclearPowerDesktopAndStartLinksOpenStandaloneAppWithTheirOwnIcon() {
        var links = children(layout)
                .filter(com.vaadin.flow.component.html.Anchor.class::isInstance)
                .filter(c -> c.getElement().getTextRecursively().equals("home.nuclearPower"))
                .toList();
        assertEquals(2, links.size());
        assertTrue(links.stream().anyMatch(c -> c.getElement().getClassList().contains("retro-shortcut")));
        assertTrue(links.stream().anyMatch(c -> c.getElement().getClassList().contains("retro-menu-item")));
        for (Component link : links) {
            assertEquals("https://nuclear.porssiohjain.fi", link.getElement().getAttribute("href"));
            assertEquals("_blank", link.getElement().getAttribute("target"));
            assertEquals("noopener noreferrer", link.getElement().getAttribute("rel"));
            assertTrue(children(link).anyMatch(c -> "icons/desktop/nuclear-power.svg".equals(c.getElement().getAttribute("src"))));
        }
        assertTrue(windows().isEmpty());
        assertTrue(tasks().isEmpty());
    }

    @Test
    void desktopRestoresFinnishSessionLocaleBeforeBuildingLabels() {
        VaadinSession session = mock(VaadinSession.class);
        when(session.getAttribute(Locale.class)).thenReturn(Locale.of("fi", "FI"));
        VaadinSession.setCurrent(session);
        try {
            ui.setLocale(Locale.US);
            var messages = new ResourceBundleMessageSource();
            messages.setBasename("translations/messages");
            messages.setDefaultEncoding("UTF-8");
            var notices = mock(ServiceNoticeService.class);
            when(notices.getNotice(any())).thenReturn(new ServiceNoticeResponse(false, "", null));
            MainLayout finnish = new MainLayout(mock(AuthService.class), new I18nService(messages), notices, mock(DeviceService.class), mock(com.nitramite.porssiohjain.services.FeatureRequestService.class));
            String text = finnish.getElement().getTextRecursively();
            assertTrue(text.contains("Käynnistä"));
            assertTrue(text.contains("Omat laitteet"));
            assertTrue(text.contains("Vesimittarit"));
            assertTrue(text.contains("Nuclear Power"));
            assertTrue(text.contains("Kirjaudu ulos"));
            assertEquals(Locale.of("fi", "FI"), ui.getLocale());
        } finally {
            VaadinSession.setCurrent(null);
        }
    }

    @Test
    void backButtonUsesFeatureParentAndIsDisabledOnList() {
        navigate("controls/42", new Div());
        Button back = windows().getFirst().getChildren().flatMap(Component::getChildren)
                .filter(c -> c instanceof Button button && button.getText().contains("desktop.back"))
                .map(Button.class::cast).findFirst().orElseThrow();
        assertTrue(back.isEnabled());
        assertEquals("controls", MainLayout.parentRoute("controls/42?tab=settings"));
        assertEquals("production-sources", MainLayout.parentRoute("production-source/2"));
        navigate("controls", new Div());
        assertFalse(back.isEnabled());
    }

    @Test
    void plannerDoesNotShowBackToASeparateSiteSelectionPage() {
        var planner = new HeatingPlannerView(mock(), mock(), mock(), mock(), mock(), mock(), mock(), mock(),
                mock(), mock(), mock(), mock(), mock(), mock(), mock(), mock(), mock());
        navigate("heating-planner/8", planner);
        Button back = windows().getFirst().getChildren().flatMap(Component::getChildren)
                .filter(c -> c instanceof Button button && button.getText().contains("desktop.back"))
                .map(Button.class::cast).findFirst().orElseThrow();
        assertFalse(back.isEnabled());
        assertFalse(back.getParent().orElseThrow().isVisible());
    }

    @Test
    void switchingWindowUpdatesUrlWithoutReplacingItsDraft() {
        Div draft = new Div("draft");
        navigate("controls/42?tab=settings", draft);
        Button task = tasks().getFirst();
        navigate("device", new Div());
        UI current = mock(UI.class);
        var page = mock(com.vaadin.flow.component.page.Page.class);
        var history = mock(com.vaadin.flow.component.page.History.class);
        when(current.getPage()).thenReturn(page);
        when(page.getHistory()).thenReturn(history);
        UI.setCurrent(current);
        task.click();
        verify(history).replaceState(isNull(), eq("controls/42?tab=settings"));
        assertTrue(draft.getParent().isPresent());
        assertEquals("draft", draft.getText());
    }

    @Test
    void navigationOnlyGuardsTheWindowWhoseContentWillBeReplaced() {
        var field = new DesktopFormStateTest.ClientTextField();
        DesktopFormState.watch(field);
        navigate("controls/42", new Div(field));
        DesktopFormStateTest.edit(field, "draft");
        var other = mock(com.vaadin.flow.router.BeforeLeaveEvent.class);
        when(other.getLocation()).thenReturn(new Location("device"));
        doReturn(DeviceView.class).when(other).getNavigationTarget();
        layout.beforeLeave(other);
        verify(other, never()).postpone();

        var back = mock(com.vaadin.flow.router.BeforeLeaveEvent.class);
        when(back.getLocation()).thenReturn(new Location("controls"));
        doReturn(ControlsView.class).when(back).getNavigationTarget();
        var continuation = mock(com.vaadin.flow.router.BeforeLeaveEvent.ContinueNavigationAction.class);
        when(back.postpone()).thenReturn(continuation);
        layout.beforeLeave(back);
        verify(back).postpone();
        var dialog = layout.getChildren().filter(c -> c instanceof com.vaadin.flow.component.dialog.Dialog)
                .map(com.vaadin.flow.component.dialog.Dialog.class::cast).findFirst().orElseThrow();
        dialog.getFooter().getElement().getChildren().flatMap(element -> element.getComponent().stream()).filter(c -> c instanceof Button button && button.getText().equals("common.cancel"))
                .map(Button.class::cast).findFirst().orElseThrow().click();
        verify(continuation).cancel();
        assertTrue(DesktopFormState.isDirty(field));
        layout.beforeLeave(back);
        var discard = layout.getChildren().filter(c -> c instanceof com.vaadin.flow.component.dialog.Dialog)
                .map(com.vaadin.flow.component.dialog.Dialog.class::cast).findFirst().orElseThrow();
        discard.getFooter().getElement().getChildren().flatMap(element -> element.getComponent().stream())
                .filter(c -> c instanceof Button button && button.getText().equals("desktop.discard"))
                .map(Button.class::cast).findFirst().orElseThrow().click();
        verify(continuation).proceed();
        assertFalse(DesktopFormState.isDirty(field));
    }

    @ParameterizedTest
    @ValueSource(strings = {"heating-planner", "heating-planner/9"})
    void changingPlannerSiteProtectsUnsavedRoomEditsInTheSameWindow(String destination) {
        Div rooms = new Div("Unsaved home rooms");
        navigate("heating-planner/8", rooms);
        DesktopFormState.markDirty(rooms);
        var navigation = mock(com.vaadin.flow.router.BeforeLeaveEvent.class);
        when(navigation.getLocation()).thenReturn(new Location(destination));
        doReturn(HeatingPlannerView.class)
                .when(navigation).getNavigationTarget();
        var continuation = mock(com.vaadin.flow.router.BeforeLeaveEvent.ContinueNavigationAction.class);
        when(navigation.postpone()).thenReturn(continuation);
        layout.beforeLeave(navigation);
        verify(navigation).postpone();
        var dialog = layout.getChildren().filter(com.vaadin.flow.component.dialog.Dialog.class::isInstance)
                .map(com.vaadin.flow.component.dialog.Dialog.class::cast).findFirst().orElseThrow();
        dialog.getFooter().getElement().getChildren().flatMap(element -> element.getComponent().stream())
                .filter(c -> c instanceof Button button && button.getText().equals("common.cancel"))
                .map(Button.class::cast).findFirst().orElseThrow().click();
        verify(continuation).cancel();
        assertTrue(DesktopFormState.isDirty(rooms));
        assertEquals("heating-planner", MainLayout.windowKey(destination));
        assertEquals("heating-planner", MainLayout.parentRoute("heating-planner/8"));
        assertEquals(1, windows().size());
    }

    @Test
    void fileMenuOpensTheRetainedCreationDialogAndTracksContentReplacement() {
        var translations = mock(I18nService.class, invocation -> invocation.getArgument(0));
        VerticalLayout list = new VerticalLayout();
        DesktopCreateDialog dialog = new DesktopCreateDialog(list, "Add new control", translations);
        list.add(dialog.openButton());
        navigate("controls", list);
        MenuBar menu = windows().getFirst().getChildren().filter(MenuBar.class::isInstance)
                .map(MenuBar.class::cast).findFirst().orElseThrow();
        var file = menu.getItems().getFirst().getSubMenu();
        assertEquals(List.of("Add new control", "desktop.close"),
                file.getItems().stream().map(item -> item.getText()).toList());
        com.vaadin.flow.component.ComponentUtil.fireEvent(file.getItems().getFirst(),
                new com.vaadin.flow.component.ClickEvent<>(file.getItems().getFirst()));
        assertTrue(dialog.isOpened());
        dialog.close();

        navigate("device", new Div());
        tasks().getFirst().click();
        com.vaadin.flow.component.ComponentUtil.fireEvent(file.getItems().getFirst(),
                new com.vaadin.flow.component.ClickEvent<>(file.getItems().getFirst()));
        assertTrue(dialog.isOpened());
        dialog.close();

        navigate("controls/42", new Div());
        assertEquals(List.of("desktop.close"), file.getItems().stream().map(item -> item.getText()).toList());
        VerticalLayout replacement = new VerticalLayout();
        DesktopCreateDialog next = new DesktopCreateDialog(replacement, "Add replacement", translations);
        replacement.add(next.openButton());
        navigate("controls", replacement);
        com.vaadin.flow.component.ComponentUtil.fireEvent(file.getItems().getFirst(),
                new com.vaadin.flow.component.ClickEvent<>(file.getItems().getFirst()));
        assertTrue(next.isOpened());
        assertFalse(dialog.isOpened());
    }

    @Test
    void unreadRequestBadgesRefreshForTheEffectiveAccountAndClearAfterReading() {
        var auth = mock(AuthService.class);
        var requests = mock(com.nitramite.porssiohjain.services.FeatureRequestService.class);
        var notices = mock(ServiceNoticeService.class);
        when(notices.getNotice(any())).thenReturn(new ServiceNoticeResponse(false, "", null));
        var messages = new ResourceBundleMessageSource();
        messages.setBasename("translations/messages");
        messages.setDefaultEncoding("UTF-8");
        ui.setLocale(Locale.ENGLISH);
        var effective = new AtomicReference<>(AccountEntity.builder().id(9L).build());
        when(requests.countOwnUnread(9L)).thenReturn(2L);
        try (var accounts = mockStatic(ViewAuthUtils.class)) {
            accounts.when(() -> ViewAuthUtils.findAuthenticatedAccount(auth)).thenAnswer(invocation -> effective.get());
            var desktop = new MainLayout(auth, new I18nService(messages), notices, mock(DeviceService.class), requests);
            var badges = children(desktop).filter(c -> c.getElement().getClassList().contains("retro-request-badge")).toList();
            assertEquals(3, badges.size());
            assertTrue(badges.stream().allMatch(c -> c.isVisible() && c.getElement().getTextRecursively().equals("+2")));
            var notification = children(desktop).filter(c -> c.getElement().getClassList().contains("retro-request-notification"))
                    .map(com.vaadin.flow.component.html.NativeButton.class::cast).findFirst().orElseThrow();
            assertTrue(notification.isVisible());
            assertTrue(notification.getElement().getAttribute("aria-label").contains("Requests with new comments: 2"));
            when(requests.listOwn(9L, 0)).thenReturn(org.springframework.data.domain.Page.empty());
            when(requests.countOwnUnread(9L)).thenReturn(0L);
            com.vaadin.flow.component.ComponentUtil.fireEvent(notification, new com.vaadin.flow.component.ClickEvent<>(notification));
            assertTrue(desktop.getChildren().filter(FeatureRequestDialog.class::isInstance)
                    .map(FeatureRequestDialog.class::cast).findFirst().orElseThrow().isOpened());
            // Refreshing the request history runs the shell callback immediately.
            assertFalse(notification.isVisible());
            assertTrue(badges.stream().noneMatch(Component::isVisible));
            effective.set(AccountEntity.builder().id(42L).build());
            when(requests.countOwnUnread(42L)).thenReturn(1L);
            desktop.refreshFeatureRequestNotifications();
            assertTrue(notification.isVisible());
            assertTrue(badges.stream().allMatch(c -> c.getElement().getTextRecursively().equals("+1")));
            verify(requests).countOwnUnread(42L);
            effective.set(null);
            desktop.refreshFeatureRequestNotifications();
            assertFalse(notification.isVisible());
            assertTrue(badges.stream().noneMatch(Component::isVisible));
        }
    }

    private java.util.stream.Stream<Component> children(Component root) {
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(root), root.getChildren().flatMap(this::children));
    }

    private Component impersonationBanner() {
        return layout.getChildren().filter(component -> component.getElement().getClassList()
                .contains("retro-impersonation-banner")).findFirst().orElseThrow();
    }

    private Button confirmButton(String text) {
        return layout.getChildren().filter(com.vaadin.flow.component.dialog.Dialog.class::isInstance)
                .map(com.vaadin.flow.component.dialog.Dialog.class::cast).filter(com.vaadin.flow.component.dialog.Dialog::isOpened)
                .flatMap(dialog -> dialog.getFooter().getElement().getChildren()).flatMap(element -> element.getComponent().stream())
                .filter(component -> component instanceof Button button && button.getText().equals(text))
                .map(Button.class::cast).findFirst().orElseThrow();
    }

    private void navigate(String path, Component content) {
        layout.showRouterLayoutContent(content);
        AfterNavigationEvent event = mock(AfterNavigationEvent.class);
        when(event.getLocation()).thenReturn(new Location(path));
        layout.afterNavigation(event);
    }

    private List<Component> windows() {
        return layout.getChildren().filter(c -> c.getElement().getClassList().contains("retro-window")).toList();
    }

    private List<Button> tasks() {
        return layout.getChildren().flatMap(Component::getChildren).flatMap(Component::getChildren)
                .filter(c -> c.getElement().getClassList().contains("retro-task-button"))
                .map(Button.class::cast).toList();
    }
}
