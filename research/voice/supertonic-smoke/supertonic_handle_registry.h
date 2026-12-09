#pragma once

#include <atomic>
#include <cstddef>
#include <cstdint>
#include <memory>
#include <mutex>
#include <unordered_map>
#include <utility>

namespace ogam::research {

/**
 * Converts opaque JNI handles into registry IDs. Every acquire copies a strong
 * shared_ptr while holding the registry mutex; erase prevents all later acquires.
 * In-flight JNI calls retain their own shared_ptr until they return, so erasing
 * a handle cannot free its object while an acquired operation is using it.
 */
template <typename Handle>
class SmokeHandleRegistry {
 public:
  using Id = uint64_t;

  Id insert(std::shared_ptr<Handle> handle) {
    if (!handle) return 0;
    const Id id = next_id_.fetch_add(1, std::memory_order_relaxed) + 1;
    std::lock_guard<std::mutex> lock(mutex_);
    handles_.emplace(id, std::move(handle));
    return id;
  }

  std::shared_ptr<Handle> acquire(Id id) const {
    if (id == 0) return {};
    std::lock_guard<std::mutex> lock(mutex_);
    const auto it = handles_.find(id);
    return it == handles_.end() ? std::shared_ptr<Handle>{} : it->second;
  }

  /** Atomically close the public handle and return its owner reference. */
  std::shared_ptr<Handle> erase(Id id) {
    if (id == 0) return {};
    std::lock_guard<std::mutex> lock(mutex_);
    const auto it = handles_.find(id);
    if (it == handles_.end()) return {};
    auto handle = std::move(it->second);
    handles_.erase(it);
    return handle;
  }

  size_t size() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return handles_.size();
  }

 private:
  std::atomic<Id> next_id_{0};
  mutable std::mutex mutex_;
  std::unordered_map<Id, std::shared_ptr<Handle>> handles_;
};

}  // namespace ogam::research
