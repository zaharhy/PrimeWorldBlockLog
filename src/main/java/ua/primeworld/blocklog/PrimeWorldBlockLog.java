package ua.primeworld.blocklog;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class PrimeWorldBlockLog extends JavaPlugin implements Listener {
    private Connection connection;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
                throw new IllegalStateException("Could not create plugin data folder");
            }
            File db = new File(getDataFolder(), "block-history.db");
            connection = DriverManager.getConnection("jdbc:sqlite:" + db.getAbsolutePath());
            try (Statement st = connection.createStatement()) {
                st.executeUpdate("CREATE TABLE IF NOT EXISTS block_history (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, world TEXT NOT NULL, x INTEGER NOT NULL, " +
                    "y INTEGER NOT NULL, z INTEGER NOT NULL, material TEXT NOT NULL, player TEXT NOT NULL, " +
                    "action TEXT NOT NULL, time INTEGER NOT NULL)");
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_block_location ON block_history(world,x,y,z,id)");
            }
        } catch (Exception e) {
            getLogger().severe("Could not open block history database: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("PrimeWorldBlockLog enabled. Block history database is ready.");
    }

    @Override
    public void onDisable() {
        if (connection != null) {
            try { connection.close(); } catch (SQLException e) { getLogger().warning(e.getMessage()); }
        }
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        Block b = event.getBlockPlaced();
        record(b, event.getPlayer().getName(), "PLACE");
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        record(b, event.getPlayer().getName(), "BREAK");
    }

    private synchronized void record(Block block, String player, String action) {
        if (connection == null) return;
        String sql = "INSERT INTO block_history(world,x,y,z,material,player,action,time) VALUES(?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            Location l = block.getLocation();
            ps.setString(1, l.getWorld().getName());
            ps.setInt(2, l.getBlockX()); ps.setInt(3, l.getBlockY()); ps.setInt(4, l.getBlockZ());
            ps.setString(5, block.getType().name());
            ps.setString(6, player); ps.setString(7, action); ps.setLong(8, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            getLogger().warning("Could not record block history: " + e.getMessage());
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        Player player = (Player) sender;
        int distance = Math.max(1, getConfig().getInt("inspect-distance", 6));
        Block target = player.getTargetBlock((java.util.Set<Material>) null, distance);
        if (target == null || target.getType() == Material.AIR) {
            player.sendMessage(color(getConfig().getString("messages.no-block", "&cПосмотри на блок.")));
            return true;
        }
        showHistory(player, target);
        return true;
    }

    private synchronized void showHistory(Player player, Block block) {
        String sql = "SELECT material,player,action,time FROM block_history WHERE world=? AND x=? AND y=? AND z=? ORDER BY id DESC LIMIT ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, block.getWorld().getName());
            ps.setInt(2, block.getX()); ps.setInt(3, block.getY()); ps.setInt(4, block.getZ());
            ps.setInt(5, Math.max(1, getConfig().getInt("history-limit", 10)));
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.isBeforeFirst()) {
                    player.sendMessage(color(getConfig().getString("messages.no-history", "&eИстории нет.")));
                    return;
                }
                player.sendMessage(color(getConfig().getString("messages.header", "&dBLOCKLOG")));
                player.sendMessage(ChatColor.GRAY + "Блок: " + ChatColor.WHITE + block.getType().name() +
                    ChatColor.GRAY + " | " + block.getWorld().getName() + " " +
                    block.getX() + ", " + block.getY() + ", " + block.getZ());
                SimpleDateFormat format = new SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.ROOT);
                while (rs.next()) {
                    String template = "PLACE".equals(rs.getString("action"))
                        ? getConfig().getString("messages.placed", "&aПоставил: &f%player% &7(%time%)")
                        : getConfig().getString("messages.broken", "&cЗламав: &f%player% &7(%time%)");
                    String line = template.replace("%player%", rs.getString("player"))
                        .replace("%time%", format.format(new Date(rs.getLong("time"))));
                    player.sendMessage(color(line));
                }
                player.sendMessage(color(getConfig().getString("messages.footer", "&8----------------")));
            }
        } catch (SQLException e) {
            getLogger().warning("Could not read block history: " + e.getMessage());
            player.sendMessage(ChatColor.RED + "Не вдалося прочитати історію блока. Перевір консоль.");
        }
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }
}
