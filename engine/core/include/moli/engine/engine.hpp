#pragma once
#include <cstddef>
#include <functional>
#include <atomic>
#include <utility>
#if !defined(__ANDROID__)
#include <stop_token>
#endif
#include <map>
#include <memory>
#include <nlohmann/json.hpp>
#include "moli/memory/memory_manager.hpp"
#include <stdexcept>
#include <string>
#include <vector>

namespace moli::engine {

// Shared JSON payload and per-step output types used by the native engine API.
using Payload = nlohmann::json;
using StepOutputs = std::map<std::string, Payload>;

// Keep the host implementation on the standard C++20 stop-token API.
// Android NDK r27 intentionally disables libc++'s incomplete stop-token
// implementation, so Android uses this small, shared-state cooperative token.
#if defined(__ANDROID__)
class CancellationToken {
public:
    CancellationToken() = default;
    [[nodiscard]] bool stop_requested() const noexcept {
        return state_ && state_->load(std::memory_order_acquire);
    }
private:
    explicit CancellationToken(std::shared_ptr<std::atomic_bool> state) noexcept
        : state_(std::move(state)) {}
    std::shared_ptr<std::atomic_bool> state_;
    friend class CancellationSource;
};

class CancellationSource {
public:
    CancellationSource() : state_(std::make_shared<std::atomic_bool>(false)) {}
    [[nodiscard]] CancellationToken get_token() const noexcept {
        return CancellationToken(state_);
    }
    [[nodiscard]] bool stop_requested() const noexcept {
        return state_->load(std::memory_order_acquire);
    }
    bool request_stop() noexcept {
        return !state_->exchange(true, std::memory_order_acq_rel);
    }
private:
    std::shared_ptr<std::atomic_bool> state_;
};
#else
using CancellationToken = std::stop_token;
using CancellationSource = std::stop_source;
#endif

struct JobRequest { std::string id; std::string goal; Payload inputs{Payload::object()}; };
struct Step { std::string id; std::string tool; Payload inputs{Payload::object()}; std::size_t max_attempts{1}; };
struct JobPlan { std::vector<Step> steps; };
struct ToolContext {
    const JobRequest& job;
    const Step& step;
    const StepOutputs& prior_outputs;
    CancellationToken cancellation;
    const Payload* previous_output{nullptr};
    std::string previous_step_id;
    std::function<void(double, const std::string&)> report_progress{};
};
struct ToolResult {
    bool success{false};
    Payload outputs{Payload::object()};
    std::string error;
    static ToolResult ok(Payload outputs = Payload::object());
    static ToolResult fail(std::string error);
};
struct ToolDescriptor {
    std::string name;
    std::string codename;
    std::string description;
    Payload input_schema{Payload::object()};
};

class Tool {
public:
    virtual ~Tool() = default;
    [[nodiscard]] virtual std::string name() const = 0;
    // Short, stable worker identity used by plans and the UI (e.g. VISION).
    [[nodiscard]] virtual std::string codename() const { return name(); }
    [[nodiscard]] virtual std::string description() const { return {}; }
    [[nodiscard]] virtual Payload input_schema() const { return Payload::object(); }
    // Every concrete Tool must declare its peak working-set estimate; there is no silent generic fallback.
    [[nodiscard]] virtual std::uint64_t estimated_memory_bytes(const Payload&) const noexcept = 0;
    virtual ToolResult execute(const ToolContext& context, const Payload& inputs) = 0;
};

class ToolRegistry {
public:
    void add(std::shared_ptr<Tool> tool);
    [[nodiscard]] std::shared_ptr<Tool> find(const std::string& name_or_codename) const;
    [[nodiscard]] bool contains(const std::string& name_or_codename) const;
    [[nodiscard]] std::vector<ToolDescriptor> describe() const;
private:
    std::map<std::string, std::shared_ptr<Tool>> tools_;
    std::map<std::string, std::string> codenames_;
};

class JobPlanner {
public:
    virtual ~JobPlanner() = default;
    virtual JobPlan create_plan(const JobRequest& job, const ToolRegistry& tools) = 0;
    // Backward-compatible cancellation-aware entry point for planners. Existing
    // planners inherit the preflight cancellation check; long-running planners
    // should override this overload and pass the token into their backend.
    virtual JobPlan create_plan(const JobRequest& job, const ToolRegistry& tools,
                                CancellationToken cancellation) {
        if (cancellation.stop_requested())
            throw std::runtime_error("Job planning cancelled");
        return create_plan(job, tools);
    }
};
enum class StepStatus { pending, running, succeeded, failed, skipped };
struct StepReport {
    std::string step_id;
    std::string tool;
    StepStatus status{StepStatus::pending};
    std::size_t attempts{0};
    Payload outputs{Payload::object()};
    std::string error;
};
struct EngineEvent { std::string job_id; std::string step_id; StepStatus status{StepStatus::pending}; std::size_t attempt{0}; std::string message; double progress{0.0}; };
using EventHandler = std::function<void(const EngineEvent&)>;
struct JobResult {
    bool success{false};
    bool cancelled{false};
    std::string job_id;
    std::string error;
    StepOutputs outputs;
    std::vector<StepReport> steps;
};

struct EngineLimits {
    std::size_t max_plan_steps{128};
    std::size_t max_attempts_per_step{3};
    std::size_t max_total_attempts{256};
    std::size_t max_job_input_bytes{4U * 1024U * 1024U};
    std::size_t max_step_input_bytes{4U * 1024U * 1024U};
    std::size_t max_step_output_bytes{16U * 1024U * 1024U};
    std::size_t max_total_output_bytes{64U * 1024U * 1024U};
};

struct EngineOptions {
    EngineLimits limits{};
    memory::Policy memory_policy{};
    std::function<memory::MemorySnapshot()> memory_probe{memory::read_system_memory};
    std::shared_ptr<memory::MemoryAdmissionController> admission_controller;
};

class Engine {
public:
    explicit Engine(const ToolRegistry& tools, EventHandler events = {}, EngineOptions options = {});
    // Direct native media operations reserve from the same MADAM controller as
    // MOLI Tools, so model inference and FFmpeg cannot independently overcommit.
    [[nodiscard]] memory::Admission acquire_external_memory(
        const std::string& reservation_id, std::uint64_t requested_bytes) const;
    bool release_external_memory(const std::string& reservation_id) const noexcept;
    [[nodiscard]] JobResult run(const JobRequest& job, const JobPlan& plan, CancellationToken cancellation = {}) const;
    [[nodiscard]] JobResult run(const JobRequest& job, JobPlanner& planner, CancellationToken cancellation = {}) const;
private:
    const ToolRegistry& tools_;
    EventHandler events_;
    std::shared_ptr<memory::MemoryAdmissionController> admission_controller_;
    EngineLimits limits_;
    void emit(const JobRequest&, const Step&, StepStatus, std::size_t, const std::string&, double progress = 0.0) const noexcept;
};
} // namespace moli::engine
