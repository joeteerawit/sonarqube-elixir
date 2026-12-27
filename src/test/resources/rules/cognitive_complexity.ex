defmodule Sample do
  def deep(a, b) do # Noncompliant
    if a do
      if b do
        case a do
          1 -> if b == 2, do: 1, else: 2
          2 -> Enum.map(b, fn x -> if x, do: 1 end)
        end
      end
    end
  end

  def flat(value) do
    case value do
      1 -> :a
      2 -> :b
      3 -> :c
      4 -> :d
      5 -> :e
      6 -> :f
      7 -> :g
      8 -> :h
      9 -> :i
      10 -> :j
      11 -> :k
      12 -> :l
      13 -> :m
      14 -> :n
      15 -> :o
      16 -> :p
      17 -> :q
    end
  end
end
