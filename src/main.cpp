// pes2013 - ReXGlue Recompiled Project

#include <rex/app/title_app.h>
#include <rex/settings_registry.h>

#include "generated/default/pes2013_init.h"

class Pes2013App : public rex::app::TitleApp {
 public:
  Pes2013App() : TitleApp("pes2013", GetRecompiledModule()) {}

#ifdef __ANDROID__
 protected:
  // Android starts the app with no command line: the game files live in a shared folder.
  rex::Result<void> OnConfigure(rex::SettingsRegistry& settings) override {
    REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, "title.game_root",
                                  "/storage/emulated/0/PES2013"));
    REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, "app.log_root",
                                  "/storage/emulated/0/PES2013/logs"));
    return TitleApp::OnConfigure(settings);
  }
#endif
};

REX_TITLE_APP(Pes2013App)
