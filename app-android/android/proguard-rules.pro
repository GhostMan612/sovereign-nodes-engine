# M11 R8 rules: engine registries resolve content by name from data
# (thing/weapon/special definitions), never by reflection over class
# names, so no broad keeps are needed. Keep the app entry point.
-keep class dev.sovereign.nodesengine.app.MainActivity { *; }
