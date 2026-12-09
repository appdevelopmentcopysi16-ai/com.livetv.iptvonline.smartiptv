package com.livetv.iptvonline.smartiptv.Main.Adapters

import android.app.Activity
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.livetv.iptvonline.smartiptv.R
import com.livetv.iptvonline.smartiptv.Main.adsmanege.CommonAds
import com.livetv.iptvonline.smartiptv.Main.model.LanguageModel

class LanguageAdapter(
    private val activity: Activity,
    private val list: List<LanguageModel>
) : RecyclerView.Adapter<LanguageAdapter.ViewHolder>() {

    private var visible: List<LanguageModel> = list
    private var selected: LanguageModel? = list.firstOrNull()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: TextView = view.findViewById(R.id.icLang)
        val ivSelected: ImageView = view.findViewById(R.id.ivSelected)
        val name: TextView = view.findViewById(R.id.tvLanguage)
        val native: TextView = view.findViewById(R.id.tvSubText)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_language, parent, false)
        return ViewHolder(view)
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        // The search box sits next to the list in the same screen layout.
        val search = (recyclerView.parent as? View)?.findViewById<EditText>(R.id.etSearchLanguage)
        search?.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private fun filter(query: String) {
        val q = query.trim()
        visible = if (q.isEmpty()) list else list.filter {
            it.name.contains(q, true) || it.nativeName.contains(q, true) || it.code.contains(q, true)
        }
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = visible.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = visible[position]
        val context = holder.itemView.context

        holder.icon.text = item.code.uppercase()
        // Native script as the title, English name underneath.
        holder.name.text = item.nativeName.removeSurrounding("(", ")")
        holder.native.text = item.name

        if (item == selected) {
            holder.ivSelected.visibility = View.VISIBLE
            holder.ivSelected.setImageResource(R.drawable.ic_selected_lang)
            holder.icon.setBackgroundResource(R.drawable.bg_lang_icon_tile_selected)
            holder.icon.setTextColor(ContextCompat.getColor(context, R.color.white))
        } else {
            holder.ivSelected.visibility = View.GONE
            holder.icon.setBackgroundResource(R.drawable.bg_lang_icon_tile)
            holder.icon.setTextColor(ContextCompat.getColor(context, R.color.color_primary))
        }

        holder.itemView.setOnClickListener {
            val currentPosition = holder.bindingAdapterPosition
            if (currentPosition == RecyclerView.NO_POSITION) return@setOnClickListener

            // captured before the ad: the tapped language is the one selected once the ad is over
            val tapped = visible[currentPosition]

            CommonAds.showIntroOptionAd(activity) {
                // the list may have been filtered meanwhile, so look both rows up again
                val previous = visible.indexOf(selected)
                selected = tapped

                if (previous != -1) notifyItemChanged(previous)
                val now = visible.indexOf(tapped)
                if (now != -1) notifyItemChanged(now)
            }
        }
    }
}
