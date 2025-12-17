## Plan: Clean Up Code & Add README with Save Command

This plan will streamline the WaterBillingSystem code by removing unwanted/commented code, create a single clear README file, and provide a command-line instruction to save the current version using Git.

### Steps
1. Review and remove unwanted/commented code (e.g., unused imports, commented JFreeChart code) in [WaterBillingSystem.java](v:\Documents\VS CODE\WaterBillingSystem (java)\WaterBillingSystem.java).
2. Ensure only necessary imports and code remain for clarity and maintainability.
3. Create a new README.md in the project root with:
   - Project description and features
   - Setup and usage instructions
   - How to run the application
   - Any dependencies (e.g., Java, SQLite JDBC)
4. Add a section in the README with the Git command to save (commit) the current version.
5. (Optional) Suggest initializing a Git repository if not already present.

### Further Considerations
1. Should the README include troubleshooting or FAQ? (Recommend for user-friendliness)
2. Confirm if any specific code sections are considered "unwanted" beyond obvious unused/commented code.
3. Optionally, include instructions for both Windows and cross-platform Java usage in the README.


cmd terminal:javac -cp ".;sqlite-jdbc-3.51.0.0.jar" WaterBillingSystem.java
             java -cp '.;sqlite-jdbc-3.51.0.0.jar' WaterBillingSystem