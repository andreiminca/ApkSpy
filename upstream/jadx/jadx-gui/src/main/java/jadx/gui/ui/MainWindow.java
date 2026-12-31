package jadx.gui.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.DisplayMode;
import java.awt.Font;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.AffineTransform;
import java.io.File;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Timer;
import java.util.TimerTask;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;

import org.exbin.bined.swing.section.SectCodeArea;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.extras.FlatInspector;
import com.formdev.flatlaf.extras.FlatUIDefaultsInspector;
import com.formdev.flatlaf.util.UIScale;

import ch.qos.logback.classic.Level;

import jadx.api.JadxArgs;
import jadx.api.JavaClass;
import jadx.api.JavaNode;
import jadx.api.ResourceFile;
import jadx.api.gui.IMainWindow;
import jadx.api.gui.code.JadxContentPanel;
import jadx.api.gui.tree.ILoadableTreeNode;
import jadx.api.gui.tree.ITreeNode;
import jadx.api.plugins.events.JadxEvents;
import jadx.api.plugins.events.types.ReloadProject;
import jadx.api.plugins.events.types.ReloadSettingsWindow;
import jadx.api.plugins.utils.CommonFileUtils;
import jadx.commons.app.JadxSystemInfo;
import jadx.core.Jadx;
import jadx.core.dex.nodes.ClassNode;
import jadx.core.dex.nodes.FieldNode;
import jadx.core.dex.nodes.MethodNode;
import jadx.core.utils.ListUtils;
import jadx.core.utils.StringUtils;
import jadx.core.utils.android.AndroidManifestParser;
import jadx.core.utils.android.AppAttribute;
import jadx.core.utils.android.ApplicationParams;
import jadx.core.utils.exceptions.JadxRuntimeException;
import jadx.core.utils.files.FileUtils;
import jadx.gui.JadxWrapper;
import jadx.gui.cache.manager.CacheManager;
import jadx.gui.device.debugger.BreakpointManager;
import jadx.gui.events.services.RenameService;
import jadx.gui.events.types.JadxGuiEventsImpl;
import jadx.gui.jobs.BackgroundExecutor;
import jadx.gui.jobs.DecompileTask;
import jadx.gui.jobs.ExportTask;
import jadx.gui.jobs.TaskStatus;
import jadx.gui.logs.LogCollector;
import jadx.gui.logs.LogOptions;
import jadx.gui.logs.LogPanel;
import jadx.gui.plugins.GuiPluginsManager;
import jadx.gui.plugins.mappings.RenameMappingsGui;
import jadx.gui.plugins.quark.QuarkDialog;
import jadx.gui.plugins.review.PluginInstaller;
import jadx.gui.plugins.review.PluginReview;
import jadx.gui.plugins.review.PluginReviewPanel;
import jadx.gui.report.ExceptionDialog;
import jadx.gui.report.JadxExceptionHandler;
import jadx.gui.settings.JadxProject;
import jadx.gui.settings.JadxSettings;
import jadx.gui.settings.data.SaveOptionEnum;
import jadx.gui.settings.ui.JadxSettingsWindow;
import jadx.gui.tree.JadxTree;
import jadx.gui.treemodel.JClass;
import jadx.gui.treemodel.JResource;
import jadx.gui.treemodel.JRoot;
import jadx.gui.ui.action.ActionModel;
import jadx.gui.ui.action.JadxGuiAction;
import jadx.gui.ui.codearea.AbstractCodeArea;
import jadx.gui.ui.codearea.AbstractCodeContentPanel;
import jadx.gui.ui.codearea.EditorViewState;
import jadx.gui.ui.codearea.theme.EditorThemeManager;
import jadx.gui.ui.dialog.ADBDialog;
import jadx.gui.ui.dialog.AboutDialog;
import jadx.gui.ui.dialog.CharsetDialog;
import jadx.gui.ui.dialog.GotoAddressDialog;
import jadx.gui.ui.dialog.PluginUpdatesDialog;
import jadx.gui.ui.dialog.SearchDialog;
import jadx.gui.ui.dialog.UpdateReleaseDialog;
import jadx.gui.ui.dock.DockingManager;
import jadx.gui.ui.dock.DockingManager.Panel;
import jadx.gui.ui.dock.PluginDock;
import jadx.gui.ui.export.ExportProjectDialog;
import jadx.gui.ui.filedialog.FileDialogWrapper;
import jadx.gui.ui.filedialog.FileOpenMode;
import jadx.gui.ui.hexviewer.HexInspectorPanel;
import jadx.gui.ui.hexviewer.HexPreviewPanel;
import jadx.gui.ui.menu.HiddenMenuItem;
import jadx.gui.ui.menu.JadxMenu;
import jadx.gui.ui.menu.JadxMenuBar;
import jadx.gui.ui.panel.IssuesPanel;
import jadx.gui.ui.panel.JDebuggerPanel;
import jadx.gui.ui.panel.ProgressPanel;
import jadx.gui.ui.popupmenu.RecentProjectsMenuListener;
import jadx.gui.ui.startpage.StartPageNode;
import jadx.gui.ui.tab.EditorSyncManager;
import jadx.gui.ui.tab.NavigationController;
import jadx.gui.ui.tab.PluginEventsTabStates;
import jadx.gui.ui.tab.QuickTabsTree;
import jadx.gui.ui.tab.TabbedPane;
import jadx.gui.ui.tab.TabsController;
import jadx.gui.ui.treenodes.UndisplayedStringsNode;
import jadx.gui.update.IUpdateResultCallback;
import jadx.gui.update.JadxMsiUpdater;
import jadx.gui.update.JadxUpdate;
import jadx.gui.update.Release;
import jadx.gui.utils.CacheObject;
import jadx.gui.utils.DesktopEntryUtils;
import jadx.gui.utils.FontUtils;
import jadx.gui.utils.ILoadListener;
import jadx.gui.utils.Icons;
import jadx.gui.utils.LafManager;
import jadx.gui.utils.Link;
import jadx.gui.utils.NLS;
import jadx.gui.utils.UiUtils;
import jadx.gui.utils.dbg.UIWatchDog;
import jadx.gui.utils.fileswatcher.LiveReloadWorker;
import jadx.gui.utils.shortcut.ShortcutsController;
import jadx.gui.utils.ui.ActionHandler;
import jadx.gui.utils.ui.ZoomActions;
import jadx.plugins.tools.JadxPluginsTools;
import jadx.plugins.tools.data.JadxPluginUpdate;

public class MainWindow extends JFrame implements IMainWindow {
	private static final Logger LOG = LoggerFactory.getLogger(MainWindow.class);

	private static final String DEFAULT_TITLE = "ApkSpy";

	private static final double BORDER_RATIO = 0.15;
	private static final double WINDOW_RATIO = 1 - BORDER_RATIO * 2;

	private final transient JadxWrapper wrapper;
	private final transient JadxSettings settings;
	private final transient CacheObject cacheObject;
	private final transient CacheManager cacheManager;
	private final transient BackgroundExecutor backgroundExecutor;
	private final transient JadxGuiEventsImpl events = new JadxGuiEventsImpl();

	private final TabsController tabsController;
	private final NavigationController navController;
	private final EditorSyncManager editorSyncManager;
	private final EditorThemeManager editorThemeManager;

	private transient @NotNull JadxProject project;

	private transient JadxGuiAction newProjectAction;
	private transient JadxGuiAction saveProjectAction;

	private transient JPanel mainPanel;
	private transient DockingManager docking;

	private JadxTree jadxTree;
	private TabbedPane tabbedPane;
	private HeapUsageBar heapUsageBar;

	private JToggleButton flatPkgButton;
	private JCheckBoxMenuItem flatPkgMenuItem;

	private JToggleButton deobfToggleBtn;
	private JCheckBoxMenuItem deobfMenuItem;

	private JCheckBoxMenuItem liveReloadMenuItem;
	private final LiveReloadWorker liveReloadWorker;

	private transient Link updateLink;
	private transient JButton updateDetailsBtn;
	private transient Release availableRelease;
	private transient JButton pluginUpdatesBtn;
	private transient List<JadxPluginUpdate> availablePluginUpdates = Collections.emptyList();
	private transient ProgressPanel progressPane;
	private transient PluginReviewPanel pluginReviewPanel;

	private transient IssuesPanel issuesPanel;
	private transient @Nullable LogPanel logPanel;
	private transient @Nullable JDebuggerPanel debuggerPanel;
	private transient @Nullable QuickTabsTree quickTabsTree;
	private transient ActionHandler quickTabsAction;

	private final List<ILoadListener> loadListeners = new ArrayList<>();
	private volatile boolean loaded;
	private transient @Nullable JadxSettingsWindow settingsWindow;
	private boolean showUndisplayedCharsDialog;

	private final ShortcutsController shortcutsController;
	private JadxMenuBar menuBar;
	private JMenu pluginsMenu;
	private JMenu viewMenu;
	private final List<JComponent> pluginDockableMenuItems = new ArrayList<>();
	public JMenu hexViewerMenu;

	private final transient RenameMappingsGui renameMappings;
	private final transient GuiPluginsManager guiPluginsManager;
	private String sessionInspectorCategory = "All";
	private String sessionInspectorFilter = "";

	public String getSessionInspectorCategory() {
		return sessionInspectorCategory;
	}

	public String getSessionInspectorFilter() {
		return sessionInspectorFilter;
	}

	public void setSessionInspectorFilters(String category, String filter) {
		this.sessionInspectorCategory = category != null ? category : "All";
		this.sessionInspectorFilter = filter != null ? filter : "";
	}

	public MainWindow(JadxSettings settings) {
		this.settings = settings;
		this.project = new JadxProject(this);
		this.wrapper = new JadxWrapper(this);
		this.guiPluginsManager = new GuiPluginsManager(this);
		this.cacheObject = new CacheObject(wrapper);
		this.liveReloadWorker = new LiveReloadWorker(this);
		this.cacheManager = new CacheManager(settings);
		this.shortcutsController = new ShortcutsController(settings);
		this.tabsController = new TabsController(this);
		this.tabsController.addListener(new PluginEventsTabStates(events()));
		this.navController = new NavigationController(this);
		this.editorThemeManager = new EditorThemeManager(settings);

		JadxEventQueue.register();
		JadxExceptionHandler.register(this);
		resetCache();
		initUI();
		this.editorSyncManager = new EditorSyncManager(this, tabbedPane);
		this.backgroundExecutor = new BackgroundExecutor(settings, progressPane);
		this.renameMappings = new RenameMappingsGui(this);
		initMenuAndToolbar();
		UiUtils.setWindowIcons(this);
		this.shortcutsController.registerMouseEventListener(this);
		loadSettings();
		initEvents();

		update();
		checkForUpdate();
		checkForPluginUpdates();
	}

	public void init() {
		pack();
		setLocationAndPosition();
		heapUsageBar.setVisible(settings.isShowHeapUsageBar());
		setVisible(true);
		if (settings.isDockQuickTabs()) {
			initQuickTabs();
			docking.restoreLayout(Panel.QUICK_TABS);
		} else {
			docking.restoreLayout();
		}
		UiUtils.bgRun(guiPluginsManager::load);
		UiUtils.bgRun(PluginInstaller::deleteReviewFiles);
		UiUtils.bgRun(dev.apkjadx.core.ClamAvScanner::syncOnStartupAsync);
		processCommandLineArgs();
	}

	private void processCommandLineArgs() {
		if (settings.getFiles().isEmpty()) {
			tabsController.selectTab(new StartPageNode());
			SwingUtilities.invokeLater(() -> new WelcomeDialog(this).setVisible(true));
		} else {
			open(FileUtils.fileNamesToPaths(settings.getFiles()), this::handleSelectClassOption);
		}
	}

	private void handleSelectClassOption() {
		if (settings.getCmdSelectClass() != null) {
			JavaNode javaNode = wrapper.searchJavaClassByFullAlias(settings.getCmdSelectClass());
			if (javaNode == null) {
				javaNode = wrapper.searchJavaClassByOrigClassName(settings.getCmdSelectClass());
			}
			if (javaNode == null) {
				JOptionPane.showMessageDialog(this,
						NLS.str("msg.cmd_select_class_error", settings.getCmdSelectClass()),
						NLS.str("error_dialog.title"), JOptionPane.ERROR_MESSAGE);
				return;
			}
			tabsController.codeJump(cacheObject.getNodeCache().makeFrom(javaNode));
		}
	}

	private void checkForUpdate() {
		if (!settings.getJadxUpdateInterval().isCheckDue(settings.getLastUpdateCheckTime(), System.currentTimeMillis())) {
			return;
		}
		new JadxUpdate().check(settings.getJadxUpdateChannel(), new IUpdateResultCallback() {
			@Override
			public void onUpdate(Release release) {
				recordUpdateCheckTime();
				SwingUtilities.invokeLater(() -> showUpdateAvailableLink(release));
			}

			@Override
			public void onNoUpdate() {
				recordUpdateCheckTime();
			}

			@Override
			public void onError(Exception e) {
				// Keep previous check timestamp so transient network errors can retry next launch
			}
		});
	}

	private void checkForUpdateManually() {
		if (Jadx.isDevVersion()) {
			JOptionPane.showMessageDialog(
					this,
					NLS.str("msg.update_dev_version"),
					NLS.str("menu.check_for_updates"),
					JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		new JadxUpdate().check(settings.getJadxUpdateChannel(), new IUpdateResultCallback() {
			@Override
			public void onUpdate(Release release) {
				recordUpdateCheckTime();
				SwingUtilities.invokeLater(() -> {
					showUpdateAvailableLink(release);
					JOptionPane.showMessageDialog(
							MainWindow.this,
							NLS.str("menu.update_label", release.getName()),
							NLS.str("menu.check_for_updates"),
							JOptionPane.INFORMATION_MESSAGE);
				});
			}

			@Override
			public void onNoUpdate() {
				recordUpdateCheckTime();
				SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
						MainWindow.this,
						NLS.str("msg.update_up_to_date", Jadx.getVersion()),
						NLS.str("menu.check_for_updates"),
						JOptionPane.INFORMATION_MESSAGE));
			}

			@Override
			public void onError(Exception e) {
				SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
						MainWindow.this,
						NLS.str("msg.update_check_failed"),
						NLS.str("menu.check_for_updates"),
						JOptionPane.WARNING_MESSAGE));
			}
		});
	}

	private void recordUpdateCheckTime() {
		settings.setLastUpdateCheckTime(System.currentTimeMillis());
		settings.syncVolatile();
	}

	private void showUpdateAvailableLink(Release release) {
		switch (settings.getJadxUpdateChannel()) {
			case STABLE:
				availableRelease = release;
				if (JadxMsiUpdater.isAutoUpdateSupported() && release.findWindowsMsiAsset() != null) {
					updateDetailsBtn.setText(NLS.str("menu.update_label", release.getName()));
					updateDetailsBtn.setVisible(true);
					updateLink.setVisible(false);
					return;
				}
				updateLink.setUrl(JadxUpdate.JADX_RELEASES_URL);
				break;
			case UNSTABLE:
				updateLink.setUrl(JadxUpdate.JADX_ARTIFACTS_URL);
				break;
		}
		updateDetailsBtn.setVisible(false);
		updateLink.setText(NLS.str("menu.update_label", release.getName()));
		updateLink.setVisible(true);
	}

	private void checkForPluginUpdates() {
		if (!settings.getPluginUpdateInterval().isCheckDue(settings.getLastPluginUpdateCheckTime(), System.currentTimeMillis())) {
			return;
		}
		runPluginUpdateCheck(false);
	}

	public void checkForPluginUpdatesManually() {
		runPluginUpdateCheck(true);
	}

	private void runPluginUpdateCheck(boolean manual) {
		getBackgroundExecutor().execute(NLS.str("menu.check_plugin_updates"), () -> {
			try {
				JadxPluginsTools tools = JadxPluginsTools.getInstance();
				List<JadxPluginUpdate> updates = tools.getInstalled().isEmpty()
						? Collections.emptyList()
						: tools.checkUpdates();
				settings.setLastPluginUpdateCheckTime(System.currentTimeMillis());
				settings.syncVolatile();
				SwingUtilities.invokeLater(() -> {
					availablePluginUpdates = updates;
					if (!updates.isEmpty()) {
						pluginUpdatesBtn.setText(NLS.str("menu.plugin_updates_label", updates.size()));
						pluginUpdatesBtn.setVisible(true);
						if (manual) {
							openPluginUpdatesDialog();
						}
					} else {
						pluginUpdatesBtn.setVisible(false);
						if (manual) {
							JOptionPane.showMessageDialog(
									MainWindow.this,
									NLS.str("msg.plugin_updates_up_to_date"),
									NLS.str("menu.check_plugin_updates"),
									JOptionPane.INFORMATION_MESSAGE);
						}
					}
				});
			} catch (Exception e) {
				LOG.warn("Plugin update check failed", e);
				if (manual) {
					SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
							MainWindow.this,
							NLS.str("msg.update_check_failed"),
							NLS.str("menu.check_plugin_updates"),
							JOptionPane.WARNING_MESSAGE));
				}
			}
		});
	}

	private void openPluginUpdatesDialog() {
		if (availablePluginUpdates.isEmpty()) {
			return;
		}
		PluginUpdatesDialog dialog = new PluginUpdatesDialog(this, availablePluginUpdates, () -> {
			availablePluginUpdates = Collections.emptyList();
			pluginUpdatesBtn.setVisible(false);
		});
		dialog.setVisible(true);
	}

	public void openFileDialog() {
		showOpenDialog(FileOpenMode.OPEN);
	}

	public void openProjectDialog() {
		showOpenDialog(FileOpenMode.OPEN_PROJECT);
	}

	private void showOpenDialog(FileOpenMode mode) {
		saveAll();
		if (!ensureProjectIsSaved()) {
			return;
		}
		FileDialogWrapper fileDialog = new FileDialogWrapper(this, mode);
		List<Path> openPaths = fileDialog.show();
		if (!openPaths.isEmpty()) {
			settings.setLastOpenFilePath(fileDialog.getCurrentDir());
			open(openPaths);
		}
	}

	public void addFiles() {
		FileDialogWrapper fileDialog = new FileDialogWrapper(this, FileOpenMode.ADD);
		List<Path> addPaths = fileDialog.show();
		if (!addPaths.isEmpty()) {
			addFiles(addPaths);
		}
	}

	public void addFiles(List<Path> addPaths) {
		project.setFilePaths(ListUtils.distinctMergeSortedLists(addPaths, project.getFilePaths()));
		reopen();
	}

	private void newProject() {
		saveAll();
		if (!ensureProjectIsSaved()) {
			return;
		}
		UiUtils.bgRun(() -> {
			closeAll();
			updateProject(new JadxProject(this));
		});
	}

	private void saveProject() {
		saveOpenTabs();
		if (!project.isSaveFileSelected()) {
			saveProjectAs();
		} else {
			project.save();
			update();
		}
	}

	private void saveProjectAs() {
		FileDialogWrapper fileDialog = new FileDialogWrapper(this, FileOpenMode.SAVE_PROJECT);
		if (project.getFilePaths().size() == 1) {
			// If there is only one file loaded we suggest saving the jadx project file next to the loaded file
			Path projectPath = getProjectPathForFile(this.project.getFilePaths().get(0));
			fileDialog.setSelectedFile(projectPath);
		}
		List<Path> saveFiles = fileDialog.show();
		if (saveFiles.isEmpty()) {
			return;
		}
		settings.setLastSaveProjectPath(fileDialog.getCurrentDir());
		Path savePath = saveFiles.get(0);
		if (!savePath.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(JadxProject.PROJECT_EXTENSION)) {
			savePath = savePath.resolveSibling(savePath.getFileName() + "." + JadxProject.PROJECT_EXTENSION);
		}
		if (Files.exists(savePath)) {
			int res = JOptionPane.showConfirmDialog(
					this,
					NLS.str("confirm.save_as_message", savePath.getFileName()),
					NLS.str("confirm.save_as_title"),
					JOptionPane.YES_NO_OPTION);
			if (res == JOptionPane.NO_OPTION) {
				return;
			}
		}
		project.saveAs(savePath);
		settings.addRecentProject(savePath);
		update();
	}

	public void removeInput(Path file) {
		int dialogResult = JOptionPane.showConfirmDialog(
				this,
				NLS.str("message.confirm_remove_script"),
				NLS.str("msg.warning_title"),
				JOptionPane.YES_NO_OPTION);
		if (dialogResult == JOptionPane.NO_OPTION) {
			return;
		}

		List<Path> inputs = project.getFilePaths();
		inputs.remove(file);
		refreshTree(inputs);
	}

	public void renameInput(Path file) {
		String newName = JOptionPane.showInputDialog(this, NLS.str("message.enter_new_name"), file.getFileName().toString());
		if (newName == null || newName.trim().isEmpty()) {
			return;
		}
		Path targetPath = file.resolveSibling(newName);

		boolean success = FileUtils.renameFile(file, targetPath);
		if (success) {
			List<Path> inputs = project.getFilePaths();
			inputs.remove(file);
			inputs.add(targetPath);

			refreshTree(inputs);
		} else {
			JOptionPane.showMessageDialog(this,
					NLS.str("message.could_not_rename"),
					NLS.str("message.errorTitle"),
					JOptionPane.ERROR_MESSAGE);
		}
	}

	private void refreshTree(List<Path> inputs) {
		project.setFilePaths(inputs);
		project.save();
		reopen();
	}

	public void open(Path path) {
		open(Collections.singletonList(path), UiUtils.EMPTY_RUNNABLE);
	}

	public void openPluginReview(PluginReview review) {
		saveAll();
		if (!ensureProjectIsSaved()) {
			return;
		}
		open(Collections.singletonList(review.getFile()), () -> {
			project.setPluginReview(review);
			UiUtils.uiRun(pluginReviewPanel::update);
		});
	}

	public void open(List<Path> paths) {
		open(paths, UiUtils.EMPTY_RUNNABLE);
	}

	private void open(List<Path> paths, Runnable onFinish) {
		saveAll();
		UiUtils.bgRun(() -> {
			closeAll();
			if (paths.size() == 1 && openSingleFile(paths.get(0), onFinish)) {
				return;
			}
			// start new project
			project = new JadxProject(this);
			project.setFilePaths(paths);
			showUndisplayedCharsDialog = false;
			loadFiles(onFinish);
		});
	}

	private boolean openSingleFile(Path singleFile, Runnable onFinish) {
		if (singleFile.getFileName() == null) {
			return false;
		}
		String fileExtension = CommonFileUtils.getFileExtension(singleFile.getFileName().toString());
		if (fileExtension != null && fileExtension.equalsIgnoreCase(JadxProject.PROJECT_EXTENSION)) {
			openProject(singleFile, onFinish);
			return true;
		}
		// check if project file already saved with default name
		Path projectPath = getProjectPathForFile(singleFile);
		if (Files.exists(projectPath)) {
			openProject(projectPath, onFinish);
			return true;
		}
		return false;
	}

	private static Path getProjectPathForFile(Path loadedFile) {
		String fileName = loadedFile.getFileName() + "." + JadxProject.PROJECT_EXTENSION;
		return loadedFile.resolveSibling(fileName);
	}

	public void reopen() {
		LOG.debug("starting reopen");
		UiUtils.bgRun(() -> {
			getBackgroundExecutor().waitForComplete();
			synchronized (ReloadProject.EVENT) {
				if (!loaded && project.getFilePaths().isEmpty()) {
					guiPluginsManager.runScheduledGlobalChanges();
					reopenComplete();
					return;
				}
				saveAll();
				closeAll();
				guiPluginsManager.runScheduledGlobalChanges();
				System.gc();
				loadFiles(this::reopenComplete);
			}
		});
	}

	private void reopenComplete() {
		UiUtils.uiRunAndWait(() -> {
			menuBar.reloadShortcuts();
			events().send(ReloadSettingsWindow.INSTANCE);
			LOG.debug("reopen complete");
		});
	}

	private void openProject(Path path, Runnable onFinish) {
		LOG.debug("Loading project: {}", path);
		project = JadxProject.load(this, path);
		settings.addRecentProject(path);
		loadFiles(onFinish);
	}

	private void loadFiles(Runnable onFinish) {
		project.verifyFiles();
		if (project.getFilePaths().isEmpty()) {
			tabsController.selectTab(new StartPageNode());
			onFinish.run();
			return;
		}
		backgroundExecutor.execute(NLS.str("progress.load"),
				() -> {
					try {
						wrapper.open();
					} catch (Exception e) {
						LOG.error("Project load error", e);
						closeAll();
					}
				},
				status -> {
					if (status == TaskStatus.CANCEL_BY_MEMORY) {
						showHeapUsageBar();
						UiUtils.errorMessage(this, NLS.str("message.memoryLow"));
						return;
					}
					if (status != TaskStatus.COMPLETE) {
						LOG.warn("Loading task incomplete, status: {}", status);
						return;
					}
					checkLoadedStatus();
					onOpen(onFinish);
				});
	}

	private void saveAll() {
		saveOpenTabs();
		project.setTreeExpansions(jadxTree.getTreeState());
		saveApkSpySession();
		BreakpointManager.saveAndExit();
	}

	java.nio.file.Path getApktoolDir() {
		return patches.getApktoolDir();
	}

	private void openQuickSymbolJump() {
		var decompiler = wrapper.getCurrentDecompiler().orElse(null);
		if (decompiler == null) {
			JOptionPane.showMessageDialog(this, "Open an APK first.", "Quick Symbol Jump", JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		List<jadx.api.JavaClass> classes = decompiler.getClassesWithInners();
		record SymItem(String label, jadx.api.JavaNode node) {
			@Override public String toString() { return label; }
		}
		List<SymItem> all = new ArrayList<>();
		for (var jc : classes) {
			all.add(new SymItem(jc.getFullName(), jc));
			for (var jm : jc.getMethods()) {
				all.add(new SymItem(jc.getFullName() + " -> " + jm.getName() + jm.getMethodNode().getMethodInfo().getShortId().substring(jm.getName().length()), jm));
			}
		}
		var dlg = new javax.swing.JDialog(this, "Quick Symbol Jump — Classes & Methods (Ctrl+G)", true);
		var filter = new javax.swing.JTextField(42);
		var listModel = new javax.swing.DefaultListModel<SymItem>();
		for (int i = 0; i < Math.min(250, all.size()); i++) listModel.addElement(all.get(i));
		var list = new javax.swing.JList<>(listModel);
		Runnable refilter = () -> {
			String q = filter.getText().trim().toLowerCase(java.util.Locale.ROOT);
			listModel.clear();
			int added = 0;
			for (var item : all) {
				if (q.isEmpty() || item.label().toLowerCase(java.util.Locale.ROOT).contains(q)) {
					listModel.addElement(item);
					if (++added >= 250) break;
				}
			}
			if (!listModel.isEmpty()) list.setSelectedIndex(0);
		};
		filter.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
			public void insertUpdate(javax.swing.event.DocumentEvent e) { refilter.run(); }
			public void removeUpdate(javax.swing.event.DocumentEvent e) { refilter.run(); }
			public void changedUpdate(javax.swing.event.DocumentEvent e) { refilter.run(); }
		});
		Runnable jump = () -> {
			var sel = list.getSelectedValue();
			if (sel != null) {
				dlg.dispose();
				tabsController.codeJump(cacheObject.getNodeCache().makeFrom(sel.node()));
			}
		};
		filter.addActionListener(e -> jump.run());
		list.addMouseListener(new java.awt.event.MouseAdapter() {
			@Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) jump.run(); }
		});
		var root = new JPanel(new BorderLayout(6, 6));
		root.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 8, 8));
		root.add(filter, BorderLayout.NORTH);
		root.add(new javax.swing.JScrollPane(list), BorderLayout.CENTER);
		dlg.setContentPane(root);
		dlg.setSize(560, 400);
		dlg.setLocationRelativeTo(this);
		dlg.setVisible(true);
	}

	private void importMappingsDialog() {
		var chooser = new javax.swing.JFileChooser();
		chooser.setDialogTitle("Import ProGuard or Tiny v2 Mapping File");
		if (chooser.showOpenDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION) return;
		try {
			Path file = chooser.getSelectedFile().toPath();
			String text = Files.readString(file);
			boolean isTiny = text.startsWith("tiny\t");
			var set = isTiny
					? dev.apkjadx.core.MappingImporter.parseTinyV2(text)
					: dev.apkjadx.core.MappingImporter.parseProguard(text);
			int res = JOptionPane.showConfirmDialog(this,
					String.format("Parsed mapping file (%s):\n• Classes: %d\n• Methods: %d\n• Fields: %d\n\nApply mappings to JADX project and reopen?",
							isTiny ? "Tiny v2" : "ProGuard",
							set.classes().size(), set.methods().size(), set.fields().size()),
					"ProGuard / Tiny Mapping Imported", JOptionPane.YES_NO_OPTION);
			if (res == JOptionPane.YES_OPTION) {
				var fmt = isTiny
						? net.fabricmc.mappingio.format.MappingFormat.TINY_2_FILE
						: net.fabricmc.mappingio.format.MappingFormat.PROGUARD_FILE;
				renameMappings.applyMappingFile(file, fmt, !isTiny);
			}
		} catch (Exception ex) {
			JOptionPane.showMessageDialog(this, ex.getMessage(), "Mapping Import Error", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void openCommandPalette(JMenu studioMenu) {
		var dlg = new javax.swing.JDialog(this, "ApkSpy — Command Palette (Ctrl+Shift+P)", true);
		dlg.setSize(520, 360);
		dlg.setLocationRelativeTo(this);
		var filter = new javax.swing.JTextField();
		var listModel = new javax.swing.DefaultListModel<JMenuItem>();
		var list = new javax.swing.JList<>(listModel);
		list.setCellRenderer((l, val, idx, sel, foc) -> {
			var lbl = new JLabel("  " + val.getText());
			lbl.setOpaque(true);
			lbl.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 8, 6, 8));
			if (sel) {
				lbl.setBackground(l.getSelectionBackground());
				lbl.setForeground(l.getSelectionForeground());
			} else {
				lbl.setBackground(l.getBackground());
				lbl.setForeground(l.getForeground());
			}
			return lbl;
		});
		List<JMenuItem> all = new ArrayList<>();
		for (int i = 0; i < studioMenu.getItemCount(); i++) {
			JMenuItem mi = studioMenu.getItem(i);
			if (mi != null && mi.isEnabled() && !"Command Palette...".equals(mi.getText())) {
				all.add(mi);
			}
		}
		Runnable refilter = () -> {
			String q = filter.getText().trim().toLowerCase(Locale.ROOT);
			listModel.clear();
			for (JMenuItem mi : all) {
				if (q.isEmpty() || mi.getText().toLowerCase(Locale.ROOT).contains(q)) {
					listModel.addElement(mi);
				}
			}
			if (!listModel.isEmpty()) list.setSelectedIndex(0);
		};
		refilter.run();
		filter.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
			public void insertUpdate(javax.swing.event.DocumentEvent e) { refilter.run(); }
			public void removeUpdate(javax.swing.event.DocumentEvent e) { refilter.run(); }
			public void changedUpdate(javax.swing.event.DocumentEvent e) { refilter.run(); }
		});
		Runnable runSelected = () -> {
			JMenuItem sel = list.getSelectedValue();
			dlg.dispose();
			if (sel != null) sel.doClick();
		};
		filter.addActionListener(e -> runSelected.run());
		filter.addKeyListener(new java.awt.event.KeyAdapter() {
			@Override public void keyPressed(java.awt.event.KeyEvent e) {
				if (e.getKeyCode() == java.awt.event.KeyEvent.VK_DOWN && list.getSelectedIndex() + 1 < listModel.size()) {
					list.setSelectedIndex(list.getSelectedIndex() + 1);
					e.consume();
				} else if (e.getKeyCode() == java.awt.event.KeyEvent.VK_UP && list.getSelectedIndex() > 0) {
					list.setSelectedIndex(list.getSelectedIndex() - 1);
					e.consume();
				} else if (e.getKeyCode() == java.awt.event.KeyEvent.VK_ESCAPE) {
					dlg.dispose();
				}
			}
		});
		list.addMouseListener(new java.awt.event.MouseAdapter() {
			@Override public void mouseClicked(java.awt.event.MouseEvent e) {
				if (e.getClickCount() == 2) runSelected.run();
			}
		});
		var p = new JPanel(new BorderLayout(6, 6));
		p.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 8, 8));
		p.add(filter, BorderLayout.NORTH);
		p.add(new JScrollPane(list), BorderLayout.CENTER);
		dlg.setContentPane(p);
		dlg.setVisible(true);
	}

	private void injectFridaGadgetDialog() {
		Path apk = currentApkPath();
		if (apk == null) {
			JOptionPane.showMessageDialog(this, "Open an APK first.", "Inject Frida Gadget", JOptionPane.WARNING_MESSAGE);
			return;
		}
		var chooser = new javax.swing.JFileChooser();
		chooser.setDialogTitle("Select frida-gadget-*.so");
		chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Native Shared Library (*.so)", "so"));
		if (chooser.showOpenDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path gadgetSo = chooser.getSelectedFile().toPath();
		String abi = (String) JOptionPane.showInputDialog(this, "Select target ABI:", "Inject Frida Gadget",
				JOptionPane.QUESTION_MESSAGE, null, dev.apkjadx.core.FridaGadgetInjector.SUPPORTED_ABIS.toArray(), "arm64-v8a");
		if (abi == null) {
			return;
		}
		String targetCls = JOptionPane.showInputDialog(this, "Target class for System.loadLibrary(\"frida-gadget\")\n(Leave blank to auto-detect Application / MainActivity):", "");
		if (targetCls == null) {
			return;
		}
		new javax.swing.SwingWorker<Path, Void>() {
			@Override
			protected Path doInBackground() throws Exception {
				Path root = Files.createTempDirectory("apkspy-gadget-");
				var ws = new dev.apkjadx.core.Workspace(root, root.resolve("apktool"), root.resolve("jadx"));
				var facade = new dev.apkjadx.core.ApktoolFacade();
				facade.decode(Files.copy(apk, root.resolve("input.apk")), ws.apktoolDir(), false);
				dev.apkjadx.core.FridaGadgetInjector.inject(ws.apktoolDir(), gadgetSo, abi, targetCls, null);
				Path out = apk.resolveSibling(apk.getFileName().toString().replaceFirst("(?i)\\.apk$", "-frida.apk"));
				var cfg = new dev.apkjadx.core.SigningConfig(dev.apkjadx.core.SigningConfig.defaultDebugKeystore(),
						"android", "debug", "android", out, true, true, true, true, null, false, false, false);
				return facade.sign(ws, cfg);
			}

			@Override
			protected void done() {
				try {
					Path signed = get();
					JOptionPane.showMessageDialog(MainWindow.this, "Frida Gadget injected & signed:\n" + signed,
							"Inject Frida Gadget", JOptionPane.INFORMATION_MESSAGE);
				} catch (Exception ex) {
					JOptionPane.showMessageDialog(MainWindow.this, ex.getMessage(), "Frida Gadget Error", JOptionPane.ERROR_MESSAGE);
				}
			}
		}.execute();
	}

	private void installFrameworkDialog() {
		var chooser = new javax.swing.JFileChooser();
		chooser.setDialogTitle("Select Android Framework APK (e.g. framework-res.apk)");
		chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Android APK (*.apk)", "apk"));
		if (chooser.showOpenDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path fw = chooser.getSelectedFile().toPath();
		new javax.swing.SwingWorker<Void, Void>() {
			@Override
			protected Void doInBackground() throws Exception {
				new dev.apkjadx.core.ApktoolFacade().installFramework(fw);
				return null;
			}

			@Override
			protected void done() {
				try {
					get();
					JOptionPane.showMessageDialog(MainWindow.this, "Framework installed: " + fw.getFileName(),
							"Apktool Framework", JOptionPane.INFORMATION_MESSAGE);
				} catch (Exception ex) {
					JOptionPane.showMessageDialog(MainWindow.this, ex.getMessage(), "Framework Error", JOptionPane.ERROR_MESSAGE);
				}
			}
		}.execute();
	}

	private void installSplitBundle() {
		var chooser = new javax.swing.JFileChooser();
		chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Split APK Bundles (*.apks, *.xapk, *.zip)", "apks", "xapk", "zip"));
		if (chooser.showOpenDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path bundle = chooser.getSelectedFile().toPath();
		new javax.swing.SwingWorker<String, Void>() {
			@Override
			protected String doInBackground() throws Exception {
				var devices = dev.apkjadx.core.ApktoolFacade.listDevices().stream()
						.filter(d -> "device".equals(d.state())).toList();
				if (devices.isEmpty()) {
					throw new IllegalStateException("No online ADB device/emulator found.");
				}
				String serial = devices.get(0).serial();
				Path tmp = Files.createTempDirectory("apkspy-split-");
				var extracted = dev.apkjadx.core.SplitApkSupport.extractBundle(bundle, tmp.resolve("raw"));
				var signed = dev.apkjadx.core.SplitApkSupport.signSplits(extracted.allApks(), tmp.resolve("signed"),
						dev.apkjadx.core.SigningConfig.defaultDebug());
				String res = dev.apkjadx.core.ApktoolFacade.installMultiple(serial, signed);
				return "Installed " + signed.size() + " splits on " + serial + ":\n" + res;
			}

			@Override
			protected void done() {
				try {
					JOptionPane.showMessageDialog(MainWindow.this, get(), "Split APK Install", JOptionPane.INFORMATION_MESSAGE);
				} catch (Exception ex) {
					JOptionPane.showMessageDialog(MainWindow.this, ex.getMessage(), "Split APK Error", JOptionPane.ERROR_MESSAGE);
				}
			}
		}.execute();
	}

	Path currentApkPath() {
		var paths = project.getFilePaths();
		if (paths.size() == 1 && paths.get(0).toString().toLowerCase(Locale.ROOT).endsWith(".apk")) {
			return paths.get(0).toAbsolutePath();
		}
		return null;
	}

	List<Path> currentProjectFiles() {
		return project.getFilePaths();
	}

	private void saveApkSpySession() {
		Path apk = currentApkPath();
		if (apk == null) {
			return;
		}
		try {
			var state = new dev.apkjadx.core.SessionState();
			state.setPatchesJson(patches.getPatchManager().toJson());
			state.setInspectorCategory(sessionInspectorCategory);
			state.setInspectorFilter(sessionInspectorFilter);
			List<dev.apkjadx.core.SessionState.BreakpointEntry> bps = BreakpointManager.getAllBreakpoints().stream()
					.map(bp -> new dev.apkjadx.core.SessionState.BreakpointEntry(bp.cls, bp.mth, bp.codeOffset))
					.toList();
			state.setBreakpoints(bps);
			List<String> open = new ArrayList<>();
			for (var tab : tabbedPane.getTabs()) {
				if (tab.getNode() instanceof JClass jc) {
					open.add(jc.getCls().getRawName());
				}
			}
			state.setOpenTabs(open);
			var sel = tabbedPane.getSelectedContentPanel();
			if (sel != null && sel.getNode() instanceof JClass jc) {
				state.setActiveTab(jc.getCls().getRawName());
			}
			state.save(dev.apkjadx.core.SessionState.sessionFileForApk(apk));
		} catch (Exception e) {
			LOG.warn("Failed to save ApkSpy session", e);
		}
	}

	private void closeAll() {
		UiUtils.notUiThreadGuard();
		cancelBackgroundJobs();
		UiUtils.uiRunAndWait(() -> {
			// before decompiler close, listeners may still need loaded data
			notifyLoadListeners(false);
			patches.reset();
			tabsController.forceCloseAllTabs();
			tabbedPane.reset();
			navController.reset();
			shortcutsController.reset();
			jadxTree.clearTree();
			UiUtils.resetClipboardOwner();
			update();
		});
		wrapper.close();
		LogCollector.getInstance().reset();
		resetCache();
	}

	private void checkLoadedStatus() {
		javax.swing.SwingUtilities.invokeLater(patches::update);
		if (!wrapper.getClasses().isEmpty()) {
			return;
		}
		int errors = issuesPanel.getErrorsCount();
		if (errors > 0) {
			int result = JOptionPane.showConfirmDialog(this,
					NLS.str("message.load_errors", errors),
					NLS.str("message.errorTitle"),
					JOptionPane.OK_CANCEL_OPTION,
					JOptionPane.ERROR_MESSAGE);
			if (result == JOptionPane.OK_OPTION) {
				showLogViewer(LogOptions.allWithLevel(Level.ERROR));
			}
		} else {
			showLogViewer(LogOptions.allWithLevel(Level.WARN));
			UiUtils.showMessageBox(this, NLS.str("message.no_classes"));
		}
	}

	private void onOpen(Runnable onFinish) {
		jadxTree.initTree();
		updateLiveReload(project.isEnableLiveReload());
		BreakpointManager.init(project.getFilePaths().get(0).toAbsolutePath().getParent());
		dev.apkjadx.core.SessionState loadedSession = loadApkSpySession();
		List<EditorViewState> openTabs = project.getOpenTabs(this);
		backgroundExecutor.startLoading(
				() -> preLoadOpenTabs(openTabs),
				() -> {
					restoreOpenTabs(openTabs);
					if (openTabs.isEmpty() && loadedSession != null) {
						restoreApkSpyOpenTabs(loadedSession);
					}
					update();
					notifyLoadListeners(true);
					onFinish.run();
					checkIfCodeHasNonPrintableChars();
					runInitialBackgroundJobs();
					prepareInitialView();
				});
		// queue tree state restore after loading task
		jadxTree.loadTreeState(project.getTreeExpansions());
	}

	private dev.apkjadx.core.SessionState loadApkSpySession() {
		Path apk = currentApkPath();
		if (apk == null) {
			return null;
		}
		Path file = dev.apkjadx.core.SessionState.sessionFileForApk(apk);
		if (!Files.isRegularFile(file)) {
			return null;
		}
		try {
			var state = dev.apkjadx.core.SessionState.load(file);
			sessionInspectorCategory = state.getInspectorCategory();
			sessionInspectorFilter = state.getInspectorFilter();
			patches.getPatchManager().importJsonString(state.getPatchesJson());
			BreakpointManager.restoreFromSession(state.getBreakpoints());
			return state;
		} catch (Exception e) {
			LOG.warn("Failed to load ApkSpy session: {}", file, e);
			return null;
		}
	}

	private void restoreApkSpyOpenTabs(dev.apkjadx.core.SessionState state) {
		var decompiler = wrapper.getCurrentDecompiler().orElse(null);
		if (decompiler == null || state.getOpenTabs().isEmpty()) {
			return;
		}
		JClass active = null;
		for (String rawName : state.getOpenTabs()) {
			for (JavaClass cls : decompiler.getClasses()) {
				if (cls.getRawName().equals(rawName)) {
					JClass jc = cacheObject.getNodeCache().makeFrom(cls);
					tabsController.codeJump(jc, false);
					if (rawName.equals(state.getActiveTab())) {
						active = jc;
					}
					break;
				}
			}
		}
		if (active != null) {
			tabsController.codeJump(active, false);
		}
	}

	private void prepareInitialView() {
		UiUtils.uiThreadGuard();
		// open single class
		wrapper.getCurrentDecompiler().ifPresent(decompiler -> {
			List<JavaClass> classes = decompiler.getClasses();
			if (classes.size() == 1) {
				JClass singleCls = cacheObject.getNodeCache().makeFrom(classes.get(0));
				tabsController.codeJump(singleCls, true);
				selectNodeInTree(singleCls);
			}
		});
	}

	public void passesReloaded() {
		UiUtils.uiThreadGuard();
		tabbedPane.reloadInactiveTabs();
		jadxTree.reloadTreePreservingState();
	}

	private void initEvents() {
		events().global().addListener(JadxEvents.RELOAD_PROJECT, ev -> UiUtils.uiRun(this::reopen));
		RenameService.init(this);
	}

	public void updateLiveReload(boolean state) {
		if (liveReloadWorker.isStarted() == state) {
			return;
		}
		project.setEnableLiveReload(state);
		liveReloadMenuItem.setEnabled(false);
		backgroundExecutor.execute(
				(state ? "Starting" : "Stopping") + " live reload",
				() -> liveReloadWorker.updateState(state),
				s -> {
					liveReloadMenuItem.setState(state);
					liveReloadMenuItem.setEnabled(true);
				});
	}

	private boolean ensureProjectIsSaved() {
		if (project.isSaved() || project.isInitial()) {
			return true;
		}
		if (project.getFilePaths().isEmpty()) {
			// ignore blank project save
			return true;
		}
		// Check if we saved settings that indicate what to do
		if (settings.getSaveOption() == SaveOptionEnum.NEVER) {
			return true;
		}
		if (settings.getSaveOption() == SaveOptionEnum.ALWAYS) {
			saveProject();
			return true;
		}

		JCheckBox remember = new JCheckBox(NLS.str("confirm.remember"));
		JLabel message = new JLabel(NLS.str("confirm.not_saved_message"));

		JPanel inner = new JPanel(new BorderLayout());
		inner.add(remember, BorderLayout.SOUTH);
		inner.add(message, BorderLayout.NORTH);

		int res = JOptionPane.showConfirmDialog(
				this,
				inner,
				NLS.str("confirm.not_saved_title"),
				JOptionPane.YES_NO_CANCEL_OPTION);
		switch (res) {
			case JOptionPane.YES_OPTION:
				if (remember.isSelected()) {
					settings.setSaveOption(SaveOptionEnum.ALWAYS);
					settings.sync();
				}
				saveProject();
				return true;

			case JOptionPane.NO_OPTION:
				if (remember.isSelected()) {
					settings.setSaveOption(SaveOptionEnum.NEVER);
					settings.sync();
				}
				return true;

			case JOptionPane.CANCEL_OPTION:
				return false;
		}
		return true;
	}

	public void updateProject(@NotNull JadxProject jadxProject) {
		this.project = jadxProject;
		UiUtils.uiRun(this::update);
	}

	public void update() {
		UiUtils.uiThreadGuard();
		newProjectAction.setEnabled(!project.isInitial());
		saveProjectAction.setEnabled(loaded && !project.isSaved());
		deobfToggleBtn.setSelected(settings.isDeobfuscationOn());
		renameMappings.onUpdate(loaded);

		Path projectPath = project.getProjectPath();
		String pathString;
		if (projectPath == null) {
			pathString = "";
		} else {
			pathString = " [" + projectPath.toAbsolutePath().getParent() + ']';
		}
		setTitle(DEFAULT_TITLE + "   —   " + (project.isSaved() ? "" : "*") + project.getName() + pathString);
	}

	protected void resetCache() {
		cacheObject.reset();
	}

	synchronized void runInitialBackgroundJobs() {
		if (settings.isAutoStartJobs()) {
			new Timer().schedule(new TimerTask() {
				@Override
				public void run() {
					requestFullDecompilation();
				}
			}, 1000);
		}
	}

	public void requestFullDecompilation() {
		if (cacheObject.isFullDecompilationFinished()) {
			return;
		}
		backgroundExecutor.execute(new DecompileTask(this));
	}

	public void resetCodeCache() {
		backgroundExecutor.execute(
				NLS.str("preferences.cache.task.delete"),
				() -> {
					try {
						getWrapper().getCurrentDecompiler().ifPresent(jadx -> {
							try {
								jadx.getArgs().getCodeCache().close();
							} catch (Exception e) {
								LOG.error("Failed to close code cache", e);
							}
							try {
								jadx.getArgs().getUsageInfoCache().close();
							} catch (Exception e) {
								LOG.error("Failed to close usage cache", e);
							}
						});
						Path cacheDir = project.getCacheDir();
						project.resetCacheDir();
						FileUtils.deleteDirIfExists(cacheDir);
					} catch (Exception e) {
						LOG.error("Error during code cache reset", e);
					}
				},
				status -> events().send(ReloadProject.EVENT));
	}

	public void cancelBackgroundJobs() {
		backgroundExecutor.cancelAll();
	}

	public void exportProject() {
		ExportProjectDialog dialog = new ExportProjectDialog(this, props -> {
			JadxArgs args = wrapper.getArgs();
			if (props.isAsGradleMode()) {
				args.setExportGradleType(props.getExportGradleType());
				args.setSkipSources(false);
				args.setSkipResources(false);
			} else {
				args.setExportGradleType(null);
				args.setSkipSources(props.isSkipSources());
				args.setSkipResources(props.isSkipResources());
			}
			backgroundExecutor.execute(new ExportTask(this, wrapper, new File(props.getExportPath())));
		});
		dialog.setVisible(true);
	}

	public void reloadTree() {
		jadxTree.reloadTree();
	}

	public void rebuildPackagesTree() {
		jadxTree.rebuildPackagesTree();
	}

	public void reloadTreePreservingState() {
		jadxTree.reloadTreePreservingState();
	}

	private void toggleFlattenPackage() {
		setFlattenPackage(!settings.isFlattenPackage());
	}

	private void setFlattenPackage(boolean isFlattenPackage) {
		settings.setFlattenPackage(isFlattenPackage);
		UiUtils.bgRun(settings::sync);

		flatPkgButton.setSelected(isFlattenPackage);
		flatPkgMenuItem.setState(isFlattenPackage);
		jadxTree.setFlattenPackage(isFlattenPackage);
	}

	private void toggleDeobfuscation() {
		boolean deobfOn = !settings.isDeobfuscationOn();
		settings.setDeobfuscationOn(deobfOn);
		settings.sync();

		deobfToggleBtn.setSelected(deobfOn);
		deobfMenuItem.setState(deobfOn);
		reopen();
	}

	public void selectNodeInTree(ITreeNode node) {
		jadxTree.selectNodeInTree(node);
	}

	public void textSearch() {
		JadxContentPanel panel = tabbedPane.getSelectedContentPanel();
		if (panel instanceof AbstractCodeContentPanel) {
			AbstractCodeArea codeArea = ((AbstractCodeContentPanel) panel).getCodeArea();
			if (codeArea != null) {
				String preferText = codeArea.getSelectedText();
				if (StringUtils.isEmpty(preferText)) {
					preferText = codeArea.getWordUnderCaret();
				}
				if (!StringUtils.isEmpty(preferText)) {
					SearchDialog.searchText(MainWindow.this, preferText);
					return;
				}
			}
		}
		SearchDialog.search(MainWindow.this, SearchDialog.SearchPreset.TEXT);
	}

	private void sendActionsToHexViewer(ActionModel action) {
		HexPreviewPanel hexPreviewPanel = getCurrentHexViewTab();
		if (hexPreviewPanel != null) {
			HexInspectorPanel inspector = hexPreviewPanel.getInspector();
			SectCodeArea hexEditor = hexPreviewPanel.getEditor();
			switch (action) {
				case HEX_VIEWER_SHOW_INSPECTOR:
					hexPreviewPanel.getInspector().setVisible(!inspector.isVisible());
					break;
				case HEX_VIEWER_CHANGE_ENCODING:
					String result = CharsetDialog.chooseCharset(this, hexEditor.getCharset().name());
					if (!StringUtils.isEmpty(result)) {
						hexEditor.setCharset(Charset.forName(result));
					}
					break;
				case HEX_VIEWER_GO_TO_ADDRESS:
					new GotoAddressDialog().showSetSelectionDialog(hexEditor);
					break;
				case HEX_VIEWER_FIND:
					hexPreviewPanel.showSearchBar();
					break;
			}
		}
	}

	public HexPreviewPanel getCurrentHexViewTab() {
		JadxContentPanel panel = tabbedPane.getSelectedContentPanel();
		if (panel instanceof AbstractCodeContentPanel) {
			Component childrenComponent = ((AbstractCodeContentPanel) panel).getChildrenComponent();
			if (childrenComponent instanceof HexPreviewPanel) {
				return (HexPreviewPanel) childrenComponent;
			}
		}
		return null;
	}

	public void updateHexViewMenuEnabled() {
		hexViewerMenu.setEnabled(getCurrentHexViewTab() != null);
	}

	public void goToMainActivity() {
		try {
			ApplicationParams results = getWrapper().getDecompiler().getApplicationParams(EnumSet.of(AppAttribute.MAIN_ACTIVITY));
			if (results == null) {
				JOptionPane.showMessageDialog(MainWindow.this,
						NLS.str("error_dialog.not_found", "AndroidManifest.xml"),
						NLS.str("error_dialog.title"),
						JOptionPane.ERROR_MESSAGE);
				return;
			}
			if (results.getMainActivity() == null) {
				throw new JadxRuntimeException("Failed to get main activity name from manifest");
			}
			JavaClass mainActivityClass = results.getMainActivityJavaClass(getWrapper().getDecompiler());
			if (mainActivityClass == null) {
				throw new JadxRuntimeException("Failed to find main activity class: " + results.getMainActivity());
			}
			tabsController.codeJump(getCacheObject().getNodeCache().makeFrom(mainActivityClass));
		} catch (Exception e) {
			LOG.error("Main activity not found", e);
			JOptionPane.showMessageDialog(MainWindow.this,
					NLS.str("error_dialog.not_found", "Main Activity"),
					NLS.str("error_dialog.title"),
					JOptionPane.ERROR_MESSAGE);
		}
	}

	public void goToApplication() {
		try {
			ApplicationParams results = getWrapper().getDecompiler().getApplicationParams(EnumSet.of(AppAttribute.APPLICATION));
			if (results == null) {
				JOptionPane.showMessageDialog(MainWindow.this,
						NLS.str("error_dialog.not_found", "AndroidManifest.xml"),
						NLS.str("error_dialog.title"),
						JOptionPane.ERROR_MESSAGE);
				return;
			}
			if (results.getApplication() == null) {
				throw new JadxRuntimeException("Failed to get application from manifest");
			}
			JavaClass applicationClass = results.getApplicationJavaClass(getWrapper().getDecompiler());
			if (applicationClass == null) {
				throw new JadxRuntimeException("Failed to find application class: " + results.getApplication());
			}
			tabsController.codeJump(getCacheObject().getNodeCache().makeFrom(applicationClass));
		} catch (Exception e) {
			LOG.error("Application not found", e);
			JOptionPane.showMessageDialog(MainWindow.this,
					NLS.str("error_dialog.not_found", "Application"),
					NLS.str("error_dialog.title"),
					JOptionPane.ERROR_MESSAGE);
		}
	}

	public void goToAndroidManifest() {
		ResourceFile androidManifest = AndroidManifestParser.getAndroidManifest(getWrapper().getResources());
		if (androidManifest == null) {
			JOptionPane.showMessageDialog(MainWindow.this,
					NLS.str("error_dialog.not_found", "AndroidManifest.xml"),
					NLS.str("error_dialog.title"),
					JOptionPane.ERROR_MESSAGE);
			return;
		}

		JResource res = new JResource(androidManifest, androidManifest.getDeobfName(), JResource.JResType.FILE);
		tabsController.codeJump(res);
	}

	private final InlinePatches patches = new InlinePatches(this);
	private transient TrafficPanel trafficPanel;

	public InlinePatches getPatches() {
		return patches;
	}

	private void initMenuAndToolbar() {
		JadxGuiAction openAction = new JadxGuiAction(ActionModel.OPEN, this::openFileDialog);
		JadxGuiAction openProject = new JadxGuiAction(ActionModel.OPEN_PROJECT, this::openProjectDialog);

		JadxGuiAction addFilesAction = new JadxGuiAction(ActionModel.ADD_FILES, () -> addFiles());
		newProjectAction = new JadxGuiAction(ActionModel.NEW_PROJECT, this::newProject);
		saveProjectAction = new JadxGuiAction(ActionModel.SAVE_PROJECT, this::saveProject);
		JadxGuiAction saveProjectAsAction = new JadxGuiAction(ActionModel.SAVE_PROJECT_AS, this::saveProjectAs);
		JadxGuiAction reloadAction = new JadxGuiAction(ActionModel.RELOAD, () -> UiUtils.uiRun(this::reopen));
		JadxGuiAction liveReloadAction = new JadxGuiAction(ActionModel.LIVE_RELOAD,
				() -> updateLiveReload(!project.isEnableLiveReload()));

		liveReloadMenuItem = new JCheckBoxMenuItem(liveReloadAction);
		liveReloadMenuItem.setState(project.isEnableLiveReload());

		JadxGuiAction exportAction = new JadxGuiAction(ActionModel.EXPORT, this::exportProject);

		JMenu recentProjects = new JadxMenu(NLS.str("menu.recent_projects"), shortcutsController);
		recentProjects.addMenuListener(new RecentProjectsMenuListener(this, recentProjects));

		hexViewerMenu = new JadxMenu(NLS.str("menu.hex_viewer"), shortcutsController);
		initHexViewMenu();

		JadxGuiAction prefsAction = new JadxGuiAction(ActionModel.PREFS, () -> openSettings());
		JadxGuiAction exitAction = new JadxGuiAction(ActionModel.EXIT, () -> closeWindow());

		flatPkgMenuItem = new JCheckBoxMenuItem(NLS.str("menu.flatten"), Icons.FLAT_PKG);
		flatPkgMenuItem.setState(settings.isFlattenPackage());

		JadxGuiAction enablePreviewTabAction = new JadxGuiAction(ActionModel.PREVIEW_TAB, () -> {
			settings.setEnablePreviewTab(!settings.isEnablePreviewTab());
		});
		enablePreviewTabAction.setSelected(settings.isEnablePreviewTab());

		JCheckBoxMenuItem heapUsageBarMenuItem = new JCheckBoxMenuItem(NLS.str("menu.heapUsageBar"));
		heapUsageBarMenuItem.setState(settings.isShowHeapUsageBar());
		heapUsageBarMenuItem.addActionListener(event -> {
			settings.setShowHeapUsageBar(!settings.isShowHeapUsageBar());
			heapUsageBar.setVisible(settings.isShowHeapUsageBar());
		});

		JCheckBoxMenuItem alwaysSelectOpened = new JCheckBoxMenuItem(NLS.str("menu.alwaysSelectOpened"));
		alwaysSelectOpened.setState(settings.isAlwaysSelectOpened());
		alwaysSelectOpened.addActionListener(event -> {
			settings.setAlwaysSelectOpened(!settings.isAlwaysSelectOpened());
			if (settings.isAlwaysSelectOpened()) {
				this.editorSyncManager.sync();
			}
		});

		quickTabsAction = new ActionHandler(ev -> {
			boolean visible = quickTabsTree == null;
			setQuickTabsVisibility(visible);
			settings.saveDockQuickTabs(visible);
		});
		quickTabsAction.setNameAndDesc(NLS.str("menu.dock_quick_tabs"));
		quickTabsAction.setIcon(Icons.QUICK_TABS);
		quickTabsAction.setSelected(settings.isDockQuickTabs());

		JadxGuiAction syncAction = new JadxGuiAction(ActionModel.SYNC, this.editorSyncManager::sync);
		JadxGuiAction textSearchAction = new JadxGuiAction(ActionModel.TEXT_SEARCH, this::textSearch);
		JadxGuiAction clsSearchAction = new JadxGuiAction(ActionModel.CLASS_SEARCH,
				() -> SearchDialog.search(MainWindow.this, SearchDialog.SearchPreset.CLASS));
		JadxGuiAction commentSearchAction = new JadxGuiAction(ActionModel.COMMENT_SEARCH,
				() -> SearchDialog.search(MainWindow.this, SearchDialog.SearchPreset.COMMENT));
		JadxGuiAction goToMainActivityAction = new JadxGuiAction(ActionModel.GO_TO_MAIN_ACTIVITY,
				this::goToMainActivity);
		JadxGuiAction goToApplicationAction = new JadxGuiAction(ActionModel.GO_TO_APPLICATION,
				this::goToApplication);
		JadxGuiAction goToAndroidManifestAction = new JadxGuiAction(ActionModel.GO_TO_ANDROID_MANIFEST, this::goToAndroidManifest);
		JadxGuiAction decompileAllAction = new JadxGuiAction(ActionModel.DECOMPILE_ALL, this::requestFullDecompilation);
		JadxGuiAction resetCacheAction = new JadxGuiAction(ActionModel.RESET_CACHE, this::resetCodeCache);
		JadxGuiAction deobfAction = new JadxGuiAction(ActionModel.DEOBF, this::toggleDeobfuscation);

		deobfToggleBtn = new JToggleButton(deobfAction);
		deobfToggleBtn.setSelected(settings.isDeobfuscationOn());
		deobfToggleBtn.setText("");

		deobfMenuItem = new JCheckBoxMenuItem(deobfAction);
		deobfMenuItem.setState(settings.isDeobfuscationOn());

		JadxGuiAction showLogAction = new JadxGuiAction(ActionModel.SHOW_LOG,
				() -> showLogViewer(LogOptions.current()));
		JadxGuiAction aboutAction = new JadxGuiAction(ActionModel.ABOUT, () -> new AboutDialog().setVisible(true));
		JadxGuiAction backAction = new JadxGuiAction(ActionModel.BACK, navController::navBack);
		JadxGuiAction backVariantAction = new JadxGuiAction(ActionModel.BACK_V, navController::navBack);
		JadxGuiAction forwardAction = new JadxGuiAction(ActionModel.FORWARD, navController::navForward);
		JadxGuiAction forwardVariantAction = new JadxGuiAction(ActionModel.FORWARD_V, navController::navForward);
		JadxGuiAction quarkAction = new JadxGuiAction(ActionModel.QUARK,
				() -> new QuarkDialog(MainWindow.this).setVisible(true));
		JadxGuiAction debuggerAction = new JadxGuiAction(ActionModel.OPEN_DEVICE,
				() -> new ADBDialog(MainWindow.this).setVisible(true));

		JMenu file = new JadxMenu(NLS.str("menu.file"), shortcutsController);
		file.setMnemonic(KeyEvent.VK_F);
		file.add(openAction);
		file.add(openProject);
		file.add(addFilesAction);
		file.addSeparator();
		file.add(newProjectAction);
		file.add(saveProjectAction);
		file.add(saveProjectAsAction);
		file.addSeparator();
		file.add(reloadAction);
		file.add(liveReloadMenuItem);
		renameMappings.addMenuActions(file);
		file.addSeparator();
		file.add(exportAction);
		file.addSeparator();
		file.add(recentProjects);
		file.addSeparator();
		file.add(prefsAction);
		file.addSeparator();
		file.add(exitAction);

		JMenu view = new JadxMenu(NLS.str("menu.view"), shortcutsController);
		view.setMnemonic(KeyEvent.VK_V);
		view.add(quickTabsAction.makeCheckBoxMenuItem());
		view.add(hexViewerMenu);
		view.add(flatPkgMenuItem);
		view.addSeparator();
		view.add(enablePreviewTabAction.makeCheckBoxMenuItem());
		view.add(syncAction);
		view.add(alwaysSelectOpened);
		view.addSeparator();
		view.add(heapUsageBarMenuItem);
		view.addSeparator();
		JMenuItem resetLayout = new JMenuItem(NLS.str("menu.reset_layout"));
		resetLayout.addActionListener(ev -> docking.resetLayout());
		view.add(resetLayout);
		viewMenu = view;

		JMenu nav = new JadxMenu(NLS.str("menu.navigation"), shortcutsController);
		nav.setMnemonic(KeyEvent.VK_N);
		nav.add(textSearchAction);
		nav.add(clsSearchAction);
		nav.add(commentSearchAction);
		nav.add(goToMainActivityAction);
		nav.add(goToApplicationAction);
		nav.add(goToAndroidManifestAction);
		nav.addSeparator();
		nav.add(backAction);
		nav.add(forwardAction);

		pluginsMenu = new JadxMenu(NLS.str("menu.plugins"), shortcutsController);
		pluginsMenu.setMnemonic(KeyEvent.VK_P);
		resetPluginsMenu();

		JMenu tools = new JadxMenu(NLS.str("menu.tools"), shortcutsController);
		tools.setMnemonic(KeyEvent.VK_T);
		tools.add(decompileAllAction);
		tools.add(resetCacheAction);
		tools.add(deobfMenuItem);
		tools.add(quarkAction);
		tools.add(debuggerAction);

		JMenu help = new JadxMenu(NLS.str("menu.help"), shortcutsController);
		help.setMnemonic(KeyEvent.VK_H);
		help.add(showLogAction);
		help.add(new JadxGuiAction(ActionModel.CHECK_FOR_UPDATES, this::checkForUpdateManually));
		help.add(new JadxGuiAction(ActionModel.CHECK_PLUGIN_UPDATES, this::checkForPluginUpdatesManually));
		if (JadxSystemInfo.IS_LINUX) {
			help.add(new JadxGuiAction(ActionModel.CREATE_DESKTOP_ENTRY, this::createDesktopEntry));
		}
		if (Jadx.isDevVersion()) {
			help.add(new AbstractAction("Show sample error report") {
				@Override
				public void actionPerformed(ActionEvent e) {
					ExceptionDialog.throwTestException();
				}
			});
		}
		if (UiUtils.JADX_GUI_DEBUG) {
			JCheckBoxMenuItem uiWatchDog = new JCheckBoxMenuItem(new ActionHandler("UI WatchDog", UIWatchDog::toggle));
			uiWatchDog.setState(UIWatchDog.onStart());
			help.add(uiWatchDog);
		}

		if (JadxSystemInfo.IS_MAC) {
			registerMacDesktopHandlers(aboutAction, prefsAction);
		} else {
			help.add(aboutAction);
		}

		menuBar = new JadxMenuBar();
		menuBar.add(file);
		menuBar.add(view);
		menuBar.add(nav);
		menuBar.add(tools);
		JMenu studio = new JMenu("ApkSpy");
		studio.add(patches.buildAction);
		studio.add(patches.deployAction);
		studio.add(patches.outputAction);
		studio.add(patches.installAction);
		studio.addSeparator();
		Action trafficAction = new AbstractAction("Traffic Proxy (Burp)...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				if (trafficPanel == null) trafficPanel = new TrafficPanel(MainWindow.this);
				trafficPanel.setVisible(true);
				trafficPanel.toFront();
			}
		};
		Action avdAction = new AbstractAction("Android VMs (AVD Manager)...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				new EmulatorDialog(MainWindow.this).setVisible(true);
			}
		};
		Action inspectorAction = new AbstractAction("RE Inspector (URLs / Secrets / Libs)...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				new InspectorDialog(MainWindow.this).setVisible(true);
			}
		};
		Action patchesAction = new AbstractAction("Patch Manager...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				new PatchesDialog(MainWindow.this, patches.getPatchManager()).setVisible(true);
			}
		};
		Action compareAction = new AbstractAction("Compare APKs...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				new ApkDiffDialog(MainWindow.this, currentApkPath()).setVisible(true);
			}
		};
		Action splitApkAction = new AbstractAction("Install Split APKs (.apks / .xapk)...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				installSplitBundle();
			}
		};
		Action fridaGadgetAction = new AbstractAction("Inject Frida Gadget (.so)...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				injectFridaGadgetDialog();
			}
		};
		Action frameworkAction = new AbstractAction("Install Apktool Framework...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				installFrameworkDialog();
			}
		};
		Action commandPaletteAction = new AbstractAction("Command Palette...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				openCommandPalette(studio);
			}
		};
		commandPaletteAction.putValue(Action.ACCELERATOR_KEY, javax.swing.KeyStroke.getKeyStroke("control shift P"));
		Action quickJumpAction = new AbstractAction("Quick Symbol Jump...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				openQuickSymbolJump();
			}
		};
		quickJumpAction.putValue(Action.ACCELERATOR_KEY, javax.swing.KeyStroke.getKeyStroke("control G"));
		Action importMappingAction = new AbstractAction("Import ProGuard / Tiny Mappings...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				importMappingsDialog();
			}
		};
		Action welcomeAction = new AbstractAction("Welcome & Diagnostics...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				new WelcomeDialog(MainWindow.this).setVisible(true);
			}
		};
		Action updateAction = new AbstractAction("Check for Updates...") {
			@Override
			public void actionPerformed(ActionEvent e) {
				WelcomeDialog.checkUpdatesDialog(MainWindow.this);
			}
		};
		studio.add(commandPaletteAction);
		studio.add(quickJumpAction);
		studio.add(importMappingAction);
		studio.add(welcomeAction);
		studio.add(updateAction);
		studio.addSeparator();
		studio.add(trafficAction);
		studio.add(avdAction);
		studio.add(inspectorAction);
		studio.add(patchesAction);
		studio.add(compareAction);
		studio.add(splitApkAction);
		studio.add(fridaGadgetAction);
		studio.add(frameworkAction);
		studio.addSeparator();
		studio.add(patches.buildLogAction);
		menuBar.add(studio);
		menuBar.add(pluginsMenu);
		menuBar.add(help);
		setJMenuBar(menuBar);

		flatPkgButton = new JToggleButton(Icons.FLAT_PKG);
		flatPkgButton.setSelected(settings.isFlattenPackage());
		ActionListener flatPkgAction = e -> toggleFlattenPackage();
		flatPkgMenuItem.addActionListener(flatPkgAction);
		flatPkgButton.addActionListener(flatPkgAction);
		flatPkgButton.setToolTipText(NLS.str("menu.flatten"));

		updateLink = new Link();
		updateLink.setVisible(false);

		pluginUpdatesBtn = new JButton();
		pluginUpdatesBtn.setVisible(false);
		pluginUpdatesBtn.addActionListener(e -> openPluginUpdatesDialog());

		updateDetailsBtn = new JButton();
		updateDetailsBtn.setVisible(false);
		updateDetailsBtn.addActionListener(e -> {
			if (availableRelease != null) {
				new UpdateReleaseDialog(this, availableRelease).setVisible(true);
			}
		});

		JToolBar toolbar = new JToolBar();
		toolbar.setFloatable(false);
		var brand = new javax.swing.JLabel("<html><b>Apk<font color='#39cce9'>Spy</font></b></html>",
				new com.formdev.flatlaf.extras.FlatSVGIcon("logos/apkspy.svg", 25, 25), javax.swing.SwingConstants.LEFT);
		brand.setFont(brand.getFont().deriveFont(java.awt.Font.BOLD, 16f));
		brand.setIconTextGap(6);
		brand.setBorder(javax.swing.BorderFactory.createEmptyBorder(3, 10, 3, 10));
		toolbar.add(brand);
		toolbar.addSeparator();
		toolbar.add(openAction);
		toolbar.add(addFilesAction);
		toolbar.addSeparator();
		toolbar.add(reloadAction);
		toolbar.addSeparator();
		toolbar.add(exportAction);
		JButton buildApk = new JButton(patches.buildAction);
		buildApk.setIcon(new com.formdev.flatlaf.extras.FlatSVGIcon("logos/build-apk.svg", 16, 16));
		buildApk.setFont(buildApk.getFont().deriveFont(java.awt.Font.BOLD));
		toolbar.add(buildApk);
		JButton deployBtn = new JButton(patches.deployAction);
		toolbar.add(deployBtn);
		JButton trafficBtn = new JButton("Traffic Proxy");
		trafficBtn.addActionListener(e -> {
			if (trafficPanel == null) trafficPanel = new TrafficPanel(MainWindow.this);
			trafficPanel.setVisible(true);
			trafficPanel.toFront();
		});
		JButton avdBtn = new JButton("Android VMs");
		avdBtn.addActionListener(e -> new EmulatorDialog(MainWindow.this).setVisible(true));
		JButton inspectBtn = new JButton("RE Inspector");
		inspectBtn.addActionListener(e -> new InspectorDialog(MainWindow.this).setVisible(true));
		JButton patchesBtn = new JButton("Patches");
		patchesBtn.addActionListener(e -> new PatchesDialog(MainWindow.this, patches.getPatchManager()).setVisible(true));
		JButton compareBtn = new JButton("Compare APKs");
		compareBtn.addActionListener(e -> new ApkDiffDialog(MainWindow.this, currentApkPath()).setVisible(true));
		JButton buildLogBtn = new JButton(patches.buildLogAction);
		toolbar.add(trafficBtn);
		toolbar.add(avdBtn);
		toolbar.add(inspectBtn);
		toolbar.add(patchesBtn);
		toolbar.add(compareBtn);
		toolbar.add(buildLogBtn);
		toolbar.add(patches.progress);
		toolbar.addSeparator();
		toolbar.add(syncAction);
		toolbar.add(flatPkgButton);
		toolbar.add(enablePreviewTabAction.makeToggleButton());
		toolbar.add(quickTabsAction.makeToggleButton());
		toolbar.addSeparator();
		toolbar.add(textSearchAction);
		toolbar.add(clsSearchAction);
		toolbar.add(commentSearchAction);
		toolbar.add(goToMainActivityAction);
		toolbar.add(goToApplicationAction);
		toolbar.add(goToAndroidManifestAction);
		toolbar.addSeparator();
		toolbar.add(backAction);
		toolbar.add(forwardAction);
		toolbar.addSeparator();
		toolbar.add(deobfToggleBtn);
		toolbar.add(quarkAction);
		toolbar.add(debuggerAction);
		toolbar.addSeparator();
		toolbar.add(showLogAction);
		toolbar.addSeparator();
		toolbar.add(prefsAction);
		toolbar.addSeparator();
		toolbar.add(Box.createHorizontalGlue());
		toolbar.add(pluginUpdatesBtn);
		toolbar.add(updateDetailsBtn);
		toolbar.add(updateLink);

		mainPanel.add(toolbar, BorderLayout.NORTH);

		nav.add(new HiddenMenuItem(backVariantAction));
		nav.add(new HiddenMenuItem(forwardVariantAction));

		shortcutsController.bind(backVariantAction);
		shortcutsController.bind(forwardVariantAction);

		addLoadListener(loaded -> {
			textSearchAction.setEnabled(loaded);
			clsSearchAction.setEnabled(loaded);
			commentSearchAction.setEnabled(loaded);
			goToMainActivityAction.setEnabled(loaded);
			goToApplicationAction.setEnabled(loaded);
			goToAndroidManifestAction.setEnabled(loaded);
			backAction.setEnabled(loaded);
			backVariantAction.setEnabled(loaded);
			forwardAction.setEnabled(loaded);
			forwardVariantAction.setEnabled(loaded);
			syncAction.setEnabled(loaded);
			exportAction.setEnabled(loaded);
			saveProjectAsAction.setEnabled(loaded);
			reloadAction.setEnabled(loaded);
			decompileAllAction.setEnabled(loaded);
			deobfAction.setEnabled(loaded);
			quarkAction.setEnabled(loaded);
			debuggerAction.setEnabled(loaded);
			resetCacheAction.setEnabled(loaded);
			return false;
		});
	}

	private void registerMacDesktopHandlers(JadxGuiAction aboutAction, JadxGuiAction prefsAction) {
		try {
			if (!Desktop.isDesktopSupported()) {
				return;
			}
			Desktop desktop = Desktop.getDesktop();
			if (desktop.isSupported(Desktop.Action.APP_ABOUT)) {
				desktop.setAboutHandler(e -> aboutAction.actionPerformed(null));
			}
			if (desktop.isSupported(Desktop.Action.APP_PREFERENCES)) {
				desktop.setPreferencesHandler(e -> prefsAction.actionPerformed(null));
			}
			if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
				desktop.setQuitHandler((e, response) -> {
					response.cancelQuit();
					UiUtils.uiRun(this::closeWindow);
				});
			}
		} catch (Throwable e) {
			LOG.error("Failed to register macOS desktop handlers", e);
		}
	}

	private void initUI() {
		setMinimumSize(new Dimension(200, 150));
		mainPanel = new JPanel(new BorderLayout());
		docking = new DockingManager(this, events());
		mainPanel.add(docking.createRootPanel(), BorderLayout.CENTER);

		jadxTree = new JadxTree(this);
		progressPane = new ProgressPanel(this, true);
		issuesPanel = new IssuesPanel(this);
		pluginReviewPanel = new PluginReviewPanel(this);
		addLoadListener(loaded -> {
			pluginReviewPanel.update();
			return false;
		});

		JPanel bottomPane = new JPanel(new BorderLayout());
		bottomPane.add(issuesPanel, BorderLayout.PAGE_START);
		bottomPane.add(pluginReviewPanel, BorderLayout.CENTER);
		bottomPane.add(progressPane, BorderLayout.PAGE_END);

		JPanel leftPane = new JPanel(new BorderLayout());
		leftPane.add(jadxTree.getFilterPanel(), BorderLayout.PAGE_START);
		leftPane.add(jadxTree.getTreeScrollPane(), BorderLayout.CENTER);
		leftPane.add(bottomPane, BorderLayout.PAGE_END);
		leftPane.setMinimumSize(new Dimension(100, 150));

		docking.setContent(Panel.TREE, leftPane);
		docking.setContent(Panel.EDITORS, emptyEditorsHint());
		tabbedPane = new TabbedPane(this, tabsController, docking.get(Panel.EDITORS));
		docking.setEditors(tabbedPane);
		docking.onClose(Panel.LOG, p -> hideDockedLog());
		docking.onClose(Panel.DEBUGGER, p -> destroyDebuggerPanel());
		docking.onClose(Panel.QUICK_TABS, p -> {
			setQuickTabsVisibility(false);
			settings.saveDockQuickTabs(false);
			quickTabsAction.setSelected(false);
		});

		new DropTarget(this, DnDConstants.ACTION_COPY, new MainDropTarget(this));

		heapUsageBar = new HeapUsageBar();
		JPanel statusBar = new JPanel(new BorderLayout());
		statusBar.add(patches.taskBar, BorderLayout.CENTER);
		statusBar.add(heapUsageBar, BorderLayout.EAST);
		mainPanel.add(statusBar, BorderLayout.SOUTH);

		setContentPane(mainPanel);
		setTitle(DEFAULT_TITLE);

		if (UiUtils.JADX_GUI_DEBUG) {
			FlatInspector.install("ctrl shift alt X");
			FlatUIDefaultsInspector.install("ctrl shift alt Y");
		}

		setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				closeWindow();
			}
		});
	}

	public void setLocationAndPosition() {
		if (settings.loadWindowPos(this)) {
			return;
		}
		GraphicsDevice gd = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
		DisplayMode mode = gd.getDisplayMode();
		AffineTransform trans = gd.getDefaultConfiguration().getDefaultTransform();
		int w = (int) (mode.getWidth() / trans.getScaleX());
		int h = (int) (mode.getHeight() / trans.getScaleY());
		setBounds((int) (w * BORDER_RATIO), (int) (h * BORDER_RATIO),
				(int) (w * WINDOW_RATIO), (int) (h * WINDOW_RATIO));
		setLocationRelativeTo(null);
	}

	private void openSettings() {
		openSettings(null);
	}

	private void openSettings(@Nullable String navigateTo) {
		JadxSettingsWindow window = new JadxSettingsWindow(MainWindow.this, settings);
		settingsWindow = window;
		window.addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosed(WindowEvent e) {
				settingsWindow = null;
			}
		});
		if (navigateTo != null) {
			window.activatePage(navigateTo);
		}
		window.setVisible(true);
	}

	public boolean isSettingsOpen() {
		return settingsWindow != null;
	}

	/**
	 * Close settings window without saving changes
	 */
	public void closeSettings() {
		JadxSettingsWindow window = settingsWindow;
		if (window != null) {
			window.cancel();
		}
	}

	public void loadSettings() {
		// queue update to not interrupt current UI tasks
		UiUtils.uiRun(this::updateUiSettings);
	}

	private void updateUiSettings() {
		boolean needUpdateUI = false;
		Font defaultUiFont = UIManager.getFont("defaultFont");
		Font uiFont = settings.getUiFont();
		if (!uiFont.equals(defaultUiFont)) {
			UIManager.put("defaultFont", uiFont);
			setFont(uiFont);
			needUpdateUI = true;
		}
		if (LafManager.updateLaf(settings)) {
			needUpdateUI = true;
		}
		editorThemeManager.setTheme(settings.getEditorTheme());

		if (UIScale.setZoomFactor(settings.getUiZoom())) {
			needUpdateUI = true;
		}
		jadxTree.loadSettings();
		tabbedPane.loadSettings();
		if (logPanel != null) {
			logPanel.loadSettings();
		}
		if (quickTabsTree != null) {
			quickTabsTree.loadSettings();
		}
		shortcutsController.loadSettings();
		if (needUpdateUI) {
			FlatLaf.updateUI();
		}
	}

	/**
	 * @return false if close was aborted (e.g. user cancelled project save prompt),
	 *         true if application close was initiated
	 */
	public boolean closeWindow() {
		return closeWindow(null);
	}

	/**
	 * @param onClosed callback invoked after all close handlers complete, right before JVM exit
	 * @return false if close was aborted (e.g. user cancelled project save prompt),
	 *         true if application close was initiated
	 */
	@SuppressWarnings("finally")
	public boolean closeWindow(Runnable onClosed) {
		saveAll();
		if (!ensureProjectIsSaved()) {
			return false;
		}
		UiUtils.bgRun(() -> {
			try {
				settings.saveWindowPos(this);
				settings.setMainWindowExtendedState(getExtendedState());
				if (debuggerPanel != null) {
					saveSplittersInfo();
				}
				UiUtils.uiRunAndWait(docking::saveLayout);
				// block UI thread to avoid settings data changes during sync
				UiUtils.uiRunAndWait(settings::syncAll);

				closeAll();
				guiPluginsManager.runGlobalUnload();
				UiUtils.uiRunAndWait(() -> {
					try {
						heapUsageBar.reset();
						editorThemeManager.unload();
						jadxTree.unload();
						docking.shutdown();
					} finally {
						dispose();
					}
				});
				if (onClosed != null) {
					onClosed.run();
				}
			} catch (Exception e) {
				LOG.error("Close window error", e);
			} finally {
				System.exit(0);
			}
		});
		return true;
	}

	private void saveOpenTabs() {
		project.saveOpenTabs(tabsController.getEditorViewStates());
	}

	private void restoreOpenTabs(List<EditorViewState> openTabs) {
		UiUtils.uiThreadGuard();
		if (openTabs.isEmpty()) {
			return;
		}
		for (EditorViewState viewState : openTabs) {
			tabsController.restoreEditorViewState(viewState);
		}
		tabsController.notifyRestoreEditorViewStateDone();
	}

	private void preLoadOpenTabs(List<EditorViewState> openTabs) {
		UiUtils.notUiThreadGuard();
		for (EditorViewState tabState : openTabs) {
			if (tabState.isHidden()) {
				continue;
			}
			ITreeNode node = tabState.getNode();
			if (node instanceof ILoadableTreeNode) {
				try {
					((ILoadableTreeNode) node).loadNode();
				} catch (Exception e) {
					LOG.warn("Failed to preload code for node: {}", node, e);
				}
			}
		}
	}

	private void saveSplittersInfo() {
		if (debuggerPanel != null) {
			settings.setDebuggerStackFrameSplitterLoc(debuggerPanel.getLeftSplitterLocation());
			settings.setDebuggerVarTreeSplitterLoc(debuggerPanel.getRightSplitterLocation());
		}
	}

	public void addLoadListener(ILoadListener loadListener) {
		this.loadListeners.add(loadListener);
		// set initial value
		loadListener.update(loaded);
	}

	public void notifyLoadListeners(boolean loaded) {
		UiUtils.uiThreadGuard();
		this.loaded = loaded;
		loadListeners.removeIf(listener -> listener.update(loaded));
	}

	public void addTreeUpdateListener(Consumer<JRoot> listener) {
		jadxTree.addTreeUpdateListener(listener);
	}

	public JadxWrapper getWrapper() {
		return wrapper;
	}

	public JadxProject getProject() {
		return project;
	}

	public TabbedPane getTabbedPane() {
		return tabbedPane;
	}

	public TabsController getTabsController() {
		return tabsController;
	}

	public NavigationController getNavController() {
		return navController;
	}

	public GuiPluginsManager getGuiPluginsManager() {
		return guiPluginsManager;
	}

	@Override
	public JadxSettings getSettings() {
		return settings;
	}

	public CacheObject getCacheObject() {
		return cacheObject;
	}

	public BackgroundExecutor getBackgroundExecutor() {
		return backgroundExecutor;
	}

	@Override
	public JadxTree getTree() {
		return jadxTree;
	}

	public JDebuggerPanel getDebuggerPanel() {
		initDebuggerPanel();
		return debuggerPanel;
	}

	public ShortcutsController getShortcutsController() {
		return shortcutsController;
	}

	public void showDebuggerPanel() {
		initDebuggerPanel();
	}

	public void destroyDebuggerPanel() {
		saveSplittersInfo();
		if (debuggerPanel != null) {
			debuggerPanel = null;
			docking.hide(Panel.DEBUGGER);
		}
	}

	public void showHeapUsageBar() {
		settings.setShowHeapUsageBar(true);
		heapUsageBar.setVisible(true);
	}

	private void initDebuggerPanel() {
		if (debuggerPanel == null) {
			debuggerPanel = new JDebuggerPanel(this);
			debuggerPanel.loadSettings();
			docking.setContent(Panel.DEBUGGER, debuggerPanel);
		}
		docking.show(Panel.DEBUGGER);
	}

	public void showLogViewer(LogOptions logOptions) {
		UiUtils.uiRun(() -> {
			if (logPanel == null) {
				logPanel = new LogPanel(this, logOptions);
				docking.setContent(Panel.LOG, logPanel);
			} else {
				logPanel.applyLogOptions(logOptions);
			}
			docking.show(Panel.LOG);
		});
	}

	private void hideDockedLog() {
		if (logPanel == null) {
			return;
		}
		logPanel.dispose();
		logPanel = null;
		docking.hide(Panel.LOG);
	}

	private JComponent emptyEditorsHint() {
		JLabel hint = new JLabel(NLS.str("dock.editors_empty"), SwingConstants.CENTER);
		hint.setForeground(UIManager.getColor("Label.disabledForeground"));
		return hint;
	}

	private void initQuickTabs() {
		if (quickTabsTree == null) {
			quickTabsTree = new QuickTabsTree(this);
			JScrollPane quickTabsScrollPane = new JScrollPane(quickTabsTree);
			quickTabsScrollPane.setMinimumSize(new Dimension(100, 150));
			docking.setContent(Panel.QUICK_TABS, quickTabsScrollPane);
		}
	}

	private void setQuickTabsVisibility(boolean visible) {
		if (visible) {
			initQuickTabs();
			docking.show(Panel.QUICK_TABS);
		} else {
			docking.hide(Panel.QUICK_TABS);
			if (quickTabsTree != null) {
				quickTabsTree.dispose();
				quickTabsTree = null;
			}
		}
	}

	public JMenu getPluginsMenu() {
		return pluginsMenu;
	}

	public DockingManager getDocking() {
		return docking;
	}

	public void setPluginDockablesMenu(List<PluginDock> docks) {
		UiUtils.uiRun(() -> {
			for (JComponent item : pluginDockableMenuItems) {
				viewMenu.remove(item);
			}
			pluginDockableMenuItems.clear();
			if (docks.isEmpty()) {
				return;
			}
			JPopupMenu.Separator separator = new JPopupMenu.Separator();
			viewMenu.add(separator);
			pluginDockableMenuItems.add(separator);
			for (PluginDock dock : docks) {
				JCheckBoxMenuItem item = new JCheckBoxMenuItem(dock.getOptions().getTitle(), dock.getOptions().getIcon());
				item.addActionListener(ev -> {
					if (dock.isShown()) {
						dock.hide();
					} else {
						dock.show();
					}
				});
				viewMenu.add(item);
				pluginDockableMenuItems.add(item);
				docking.onPluginDockChange(dock, shown -> item.setSelected(shown));
			}
		});
	}

	public void resetPluginsMenu() {
		UiUtils.uiRun(() -> {
			pluginsMenu.removeAll();
			pluginsMenu.add(new ActionHandler(() -> openSettings("PluginSettingsGroup.class"))
					.withNameAndDesc(NLS.str("preferences.plugins.manage")));
		});
	}

	public void addToPluginsMenu(Action item) {
		UiUtils.uiRun(() -> {
			if (pluginsMenu.getMenuComponentCount() == 1) {
				pluginsMenu.addSeparator();
			}
			pluginsMenu.add(item);
		});
	}

	private void createDesktopEntry() {
		if (DesktopEntryUtils.createDesktopEntry()) {
			JOptionPane.showMessageDialog(this, NLS.str("message.desktop_entry_creation_success"),
					NLS.str("message.success_title"), JOptionPane.INFORMATION_MESSAGE);
		} else {
			JOptionPane.showMessageDialog(this, NLS.str("message.desktop_entry_creation_error"),
					NLS.str("message.errorTitle"), JOptionPane.ERROR_MESSAGE);
		}
	}

	private void checkIfCodeHasNonPrintableChars() {
		if (getSettings().isRenamePrintable() || getSettings().isDeobfuscationOn()) {
			return;
		}

		if (showUndisplayedCharsDialog) {
			return;
		}

		StringBuilder nonDisplayString = new StringBuilder();

		List<ClassNode> classes = wrapper.getRootNode().getClasses(true);
		Font font = getSettings().getCodeFont();
		boolean hasNonDisplayable = false;

		for (ClassNode cls : classes) {
			String className = cls.getRawName();
			if (!FontUtils.canStringBeDisplayed(className, font)) {
				hasNonDisplayable = true;
				nonDisplayString.append(className);
				nonDisplayString.append("\n");
			}

			for (MethodNode methodNode : cls.getMethods()) {
				String methodName = methodNode.getName();
				if (!FontUtils.canStringBeDisplayed(methodName, font)) {
					hasNonDisplayable = true;
					nonDisplayString.append(methodName);
					nonDisplayString.append("\n");
				}
			}

			for (FieldNode fieldNode : cls.getFields()) {
				String fieldName = fieldNode.getName();
				if (!FontUtils.canStringBeDisplayed(fieldName, font)) {
					hasNonDisplayable = true;
					nonDisplayString.append(fieldName);
					nonDisplayString.append("\n");
				}
			}
		}

		if (hasNonDisplayable) {
			showUndisplayedCharsDialog = true;
			int dialogResult = JOptionPane.showConfirmDialog(this,
					NLS.str("msg.non_displayable_chars", font.getFontName()),
					NLS.str("msg.warning_title"),
					JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
			if (dialogResult == JOptionPane.YES_OPTION) {
				tabsController.selectTab(new UndisplayedStringsNode(nonDisplayString.toString()));
			}
		}
	}

	public RenameMappingsGui getRenameMappings() {
		return renameMappings;
	}

	public CacheManager getCacheManager() {
		return cacheManager;
	}

	public EditorThemeManager getEditorThemeManager() {
		return editorThemeManager;
	}

	public JadxGuiEventsImpl events() {
		return events;
	}

	@Override
	public void registerZoomActions(JComponent component, Runnable update) {
		ZoomActions.register(component, settings, update);
	}

	private void initHexViewMenu() {
		hexViewerMenu.setEnabled(false);

		JadxGuiAction showInspectorAction = new JadxGuiAction(ActionModel.HEX_VIEWER_SHOW_INSPECTOR,
				() -> sendActionsToHexViewer(ActionModel.HEX_VIEWER_SHOW_INSPECTOR));
		JCheckBoxMenuItem showInspectorMenuItem = new JCheckBoxMenuItem(showInspectorAction);

		JadxGuiAction changeEncoding = new JadxGuiAction(ActionModel.HEX_VIEWER_CHANGE_ENCODING,
				() -> sendActionsToHexViewer(ActionModel.HEX_VIEWER_CHANGE_ENCODING));
		JadxGuiAction goToAddress = new JadxGuiAction(ActionModel.HEX_VIEWER_GO_TO_ADDRESS,
				() -> sendActionsToHexViewer(ActionModel.HEX_VIEWER_GO_TO_ADDRESS));

		JadxGuiAction findAction = new JadxGuiAction(ActionModel.HEX_VIEWER_FIND,
				() -> sendActionsToHexViewer(ActionModel.HEX_VIEWER_FIND));

		hexViewerMenu.add(showInspectorMenuItem);
		hexViewerMenu.add(changeEncoding);
		hexViewerMenu.add(goToAddress);
		hexViewerMenu.addSeparator();
		hexViewerMenu.add(findAction);
	}
}
