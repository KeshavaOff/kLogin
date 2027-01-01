package fr.keshava.klogin;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Consumer;

/** Menus natifs (Dialog API). */
final class Menus {
    private final KLogin plugin;

    Menus(KLogin plugin) { this.plugin = plugin; }

    void login(Player p, String info) {
        show(p, t("menu.titre-connexion"), info, List.of(input("mdp", t("menu.mot-de-passe"))), t("menu.bouton-connexion"),
                v -> plugin.login(p, text(v, "mdp")), t("menu.bouton-chat"));
    }

    void register(Player p, String info) {
        show(p, t("menu.titre-inscription"), info,
                List.of(input("mdp", t("menu.mot-de-passe")), input("confirm", t("menu.confirmation"))), t("menu.bouton-inscription"),
                v -> plugin.register(p, text(v, "mdp"), text(v, "confirm")), t("menu.bouton-chat"));
    }

    void change(Player p, String info) {
        show(p, t("menu.titre-changement"), info,
                List.of(input("ancien", t("menu.ancien")), input("nouveau", t("menu.nouveau"))), t("menu.bouton-valider"),
                v -> plugin.change(p, text(v, "ancien"), text(v, "nouveau")), t("menu.bouton-annuler"));
    }

    private String t(String key) { return plugin.t(key); }

    private static String text(DialogResponseView view, String key) {
        String value = view.getText(key);
        return value == null ? "" : value;
    }

    private DialogInput input(String key, String label) {
        return DialogInput.text(key, KLogin.color("<#FFD54A>" + label))
                .maxLength(plugin.getConfig().getInt("longueur-max")).build();
    }

    private void show(Player p, String title, String info, List<DialogInput> inputs,
                      String okLabel, Consumer<DialogResponseView> action, String cancelLabel) {
        var options = ClickCallback.Options.builder().uses(1).build();
        ActionButton ok = ActionButton.builder(KLogin.color("<#FF8C00><bold>" + okLabel))
                .action(DialogAction.customClick(
                        (view, audience) -> Bukkit.getScheduler().runTask(plugin, () -> action.accept(view)), options))
                .build();
        ActionButton cancel = ActionButton.builder(KLogin.color("<#FFD54A>" + cancelLabel)).build();
        Component head = KLogin.color("<bold><gradient:#FF8C00:#FFD54A>✦ " + title + " ✦");
        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(head)
                        .canCloseWithEscape(false)
                        .body(List.of(DialogBody.plainMessage(KLogin.color("<#FFD54A>" + info))))
                        .inputs(inputs)
                        .build())
                .type(DialogType.confirmation(ok, cancel))));
    }
}
