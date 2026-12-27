defmodule Sample do
  def os(name), do: :os.cmd(~c"convert #{name}") # Noncompliant
  def shell(name), do: System.shell("convert " <> name) # Noncompliant
  def sh(name), do: System.cmd("sh", ["-c", "convert #{name}"]) # Noncompliant
  def port(name), do: Port.open({:spawn, "convert #{name}"}, []) # Noncompliant

  def assigned(name) do
    command = "convert #{name}"
    System.shell(command) # Noncompliant
  end

  @tool "convert"
  def constant, do: System.shell("#{@tool} --version")
  def arguments(name), do: System.cmd("convert", ["--name=#{name}"])
  def executable(path), do: Port.open({:spawn_executable, path}, args: ["#{path}"])
end
