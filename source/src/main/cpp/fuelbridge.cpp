#include <jni.h>
#include <algorithm>
#include <cmath>
#include <mutex>
#include <sstream>
#include <string>
#include <unordered_map>

namespace {
struct Tank { double litres; double capacity; };
std::mutex mutex_;
std::unordered_map<jlong, Tank> tanks;
constexpr double DEFAULT_CAPACITY = 60.0;
Tank& getTank(jlong id) {
    auto [it, inserted] = tanks.try_emplace(id, Tank{DEFAULT_CAPACITY, DEFAULT_CAPACITY});
    (void)inserted;
    return it->second;
}
bool valid(jlong id, double value) { return id > 0 && std::isfinite(value); }
}

extern "C" JNIEXPORT jdouble JNICALL
Java_com_thegwchr_fuzzy_fuel_FuelBridge_nativeUpdate(JNIEnv*, jclass, jlong id, jdouble speedKmh, jdouble elapsedSeconds, jdouble litresPer100Km) {
    if (id <= 0 || !std::isfinite(speedKmh) || !std::isfinite(elapsedSeconds) || !std::isfinite(litresPer100Km) || elapsedSeconds < 0 || litresPer100Km < 0) return -1.0;
    std::lock_guard<std::mutex> guard(mutex_);
    Tank& t = getTank(id);
    const double km = std::max(0.0, speedKmh) * elapsedSeconds / 3600.0;
    t.litres = std::max(0.0, t.litres - km * litresPer100Km / 100.0);
    return t.litres;
}

extern "C" JNIEXPORT jdouble JNICALL
Java_com_thegwchr_fuzzy_fuel_FuelBridge_nativeUpdateIdle(JNIEnv*, jclass, jlong id, jdouble elapsedSeconds, jdouble litresPerHour) {
    if (id <= 0 || !std::isfinite(elapsedSeconds) || !std::isfinite(litresPerHour) || elapsedSeconds < 0 || litresPerHour < 0) return -1.0;
    std::lock_guard<std::mutex> guard(mutex_);
    Tank& t = getTank(id);
    t.litres = std::max(0.0, t.litres - (elapsedSeconds / 3600.0) * litresPerHour);
    return t.litres;
}

extern "C" JNIEXPORT jdouble JNICALL
Java_com_thegwchr_fuzzy_fuel_FuelBridge_nativeRefuel(JNIEnv*, jclass, jlong id, jdouble amount) {
    if (!valid(id, amount) || amount < 0) return -1.0;
    std::lock_guard<std::mutex> guard(mutex_);
    Tank& t = getTank(id);
    t.litres = std::min(t.capacity, t.litres + amount);
    return t.litres;
}

extern "C" JNIEXPORT void JNICALL
Java_com_thegwchr_fuzzy_fuel_FuelBridge_nativeSetTank(JNIEnv*, jclass, jlong id, jdouble capacity, jdouble litres) {
    if (id <= 0 || !std::isfinite(capacity) || !std::isfinite(litres) || capacity <= 0) return;
    std::lock_guard<std::mutex> guard(mutex_);
    tanks[id] = Tank{std::clamp(litres, 0.0, capacity), capacity};
}

extern "C" JNIEXPORT void JNICALL
Java_com_thegwchr_fuzzy_fuel_FuelBridge_nativeEnsureTank(JNIEnv*, jclass, jlong id, jdouble capacity) {
    if (id <= 0 || !std::isfinite(capacity) || capacity <= 0) return;
    std::lock_guard<std::mutex> guard(mutex_);
    tanks.try_emplace(id, Tank{capacity, capacity});
}

extern "C" JNIEXPORT jdouble JNICALL
Java_com_thegwchr_fuzzy_fuel_FuelBridge_nativeGetFuel(JNIEnv*, jclass, jlong id) {
    if (id <= 0) return -1.0;
    std::lock_guard<std::mutex> guard(mutex_);
    return getTank(id).litres;
}

extern "C" JNIEXPORT jdouble JNICALL
Java_com_thegwchr_fuzzy_fuel_FuelBridge_nativeGetCapacity(JNIEnv*, jclass, jlong id) {
    if (id <= 0) return -1.0;
    std::lock_guard<std::mutex> guard(mutex_);
    return getTank(id).capacity;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_thegwchr_fuzzy_fuel_FuelBridge_nativeSaveData(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> guard(mutex_);
    std::ostringstream out;
    out.precision(17);
    for (const auto& entry : tanks) out << entry.first << ',' << entry.second.capacity << ',' << entry.second.litres << '\n';
    const std::string data = out.str();
    return env->NewStringUTF(data.c_str());
}

extern "C" JNIEXPORT jint JNICALL
Java_com_thegwchr_fuzzy_fuel_FuelBridge_nativeLoadData(JNIEnv* env, jclass, jstring serialized) {
    if (serialized == nullptr) return -1;
    const char* chars = env->GetStringUTFChars(serialized, nullptr);
    if (chars == nullptr) return -1;
    std::istringstream input(chars);
    env->ReleaseStringUTFChars(serialized, chars);
    std::unordered_map<jlong, Tank> loaded;
    std::string line;
    while (std::getline(input, line)) {
        if (line.empty()) continue;
        std::istringstream row(line);
        std::string idText, capacityText, litresText, extra;
        if (!std::getline(row, idText, ',') || !std::getline(row, capacityText, ',') || !std::getline(row, litresText, ',') || std::getline(row, extra, ',')) return -2;
        try {
            size_t a=0,b=0,c=0;
            const long long id=std::stoll(idText,&a);
            const double capacity=std::stod(capacityText,&b);
            const double litres=std::stod(litresText,&c);
            if (a!=idText.size() || b!=capacityText.size() || c!=litresText.size() || id<=0 || !std::isfinite(capacity) || !std::isfinite(litres) || capacity<=0) return -2;
            loaded[static_cast<jlong>(id)] = Tank{std::clamp(litres,0.0,capacity),capacity};
        } catch (...) { return -2; }
    }
    const jint count=static_cast<jint>(loaded.size());
    { std::lock_guard<std::mutex> guard(mutex_); tanks.swap(loaded); }
    return count;
}
