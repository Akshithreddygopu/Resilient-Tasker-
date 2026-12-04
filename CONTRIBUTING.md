# Contributing to Resilient Tasker

Thank you for your interest in contributing to **Resilient Tasker**!

## Development Workflow

1. **Fork & Clone** the repository:
   ```bash
   git clone https://github.com/Akshithreddygopu/Resilient-Tasker-.git
   cd Resilient-Tasker-
   ```
2. **Create a feature branch**:
   ```bash
   git checkout -b feature/your-feature-name
   ```
3. **Follow Code Standards**:
   - Java 21 syntax and Spring Boot 3 conventions.
   - Keep controllers thin and place scheduling/business logic in `@Service` classes.
   - Never hold `@Transactional` database transactions open during task execution.
   - Keep formatting consistent with `.editorconfig`.
4. **Run All Tests Before Submitting**:
   ```bash
   mvn clean test
   ```
   Ensure all unit and integration tests pass with zero failures.
5. **Commit & Open a Pull Request**:
   - Write clear, concise commit messages describing *what* changed and *why*.
   - Reference any relevant issue or requirement in your PR description.
