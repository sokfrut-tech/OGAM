#include "supertonic_handle_registry.h"

#include <atomic>
#include <cassert>
#include <cstdint>
#include <iostream>
#include <memory>
#include <thread>
#include <vector>

namespace {

struct TestHandle {
  explicit TestHandle(std::atomic<int>* destroyed) : destroyed(destroyed) {}
  ~TestHandle() { destroyed->fetch_add(1, std::memory_order_relaxed); }
  std::atomic<int>* destroyed;
  std::atomic<int> operations{0};
};

using Registry = ogam::research::SmokeHandleRegistry<TestHandle>;

void test_erase_blocks_new_acquires_but_inflight_reference_survives() {
  std::atomic<int> destroyed{0};
  Registry registry;
  const auto id = registry.insert(std::make_shared<TestHandle>(&destroyed));
  auto in_flight = registry.acquire(id);
  assert(id != 0 && in_flight);
  auto owner = registry.erase(id);
  assert(owner);
  assert(!registry.acquire(id));
  assert(registry.size() == 0);
  owner.reset();
  assert(destroyed.load(std::memory_order_relaxed) == 0);
  in_flight->operations.fetch_add(1, std::memory_order_relaxed);
  in_flight.reset();
  assert(destroyed.load(std::memory_order_relaxed) == 1);
}

void test_concurrent_acquire_erase_stress() {
  std::atomic<int> destroyed{0};
  Registry registry;
  const auto id = registry.insert(std::make_shared<TestHandle>(&destroyed));
  std::atomic<bool> start{false};
  std::atomic<int> acquired{0};
  std::vector<std::thread> workers;
  for (int i = 0; i < 8; ++i) {
    workers.emplace_back([&]() {
      while (!start.load(std::memory_order_acquire)) {}
      for (int n = 0; n < 10000; ++n) {
        auto handle = registry.acquire(id);
        if (handle) {
          handle->operations.fetch_add(1, std::memory_order_relaxed);
          acquired.fetch_add(1, std::memory_order_relaxed);
        }
      }
    });
  }
  start.store(true, std::memory_order_release);
  while (acquired.load(std::memory_order_acquire) == 0) std::this_thread::yield();
  auto owner = registry.erase(id);
  for (auto& worker : workers) worker.join();
  owner.reset();
  assert(!registry.acquire(id));
  assert(registry.size() == 0);
  assert(acquired.load(std::memory_order_relaxed) > 0);
  assert(destroyed.load(std::memory_order_relaxed) == 1);
}

void test_stale_and_duplicate_destroy_are_safe() {
  std::atomic<int> destroyed{0};
  Registry registry;
  const auto id = registry.insert(std::make_shared<TestHandle>(&destroyed));
  auto first = registry.erase(id);
  auto second = registry.erase(id);
  assert(first);
  assert(!second);
  first.reset();
  assert(destroyed.load(std::memory_order_relaxed) == 1);
}

}  // namespace

int main() {
  test_erase_blocks_new_acquires_but_inflight_reference_survives();
  test_concurrent_acquire_erase_stress();
  test_stale_and_duplicate_destroy_are_safe();
  std::cout << "supertonic_handle_registry_test: all 3 scenarios passed\n";
  return 0;
}
